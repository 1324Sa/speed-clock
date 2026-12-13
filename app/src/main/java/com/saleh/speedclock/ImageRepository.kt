package com.saleh.speedclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.text.Html
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Random

/**
 * Supplies background photos. Runs only on one background thread.
 *  - Online: professional photos from Wikimedia Commons (Quality Images first),
 *    with LoremFlickr as a backup source.
 *  - Local: any folder of photos the user picks on the phone.
 *  - Offline: re-uses photos already downloaded (cache).
 */
class ImageRepository(private val ctx: Context) {

    data class Item(val url: String, val credit: String)
    data class Loaded(val bitmap: Bitmap, val credit: String)

    data class Category(val key: String, val label: String, val queries: List<String>, val flickrTag: String)

    companion object {
        const val SOURCE_ONLINE = 0
        const val SOURCE_LOCAL = 1
        const val SOURCE_BOTH = 2

        val CATEGORIES = listOf(
            Category("F1", "Formula 1", listOf("Formula One car", "Formula 1 Grand Prix", "Formula One race"), "formula1"),
            Category("Racing", "Racing", listOf("racing car circuit", "motorsport race", "touring car race", "GT racing car"), "racecar"),
            Category("Supercars", "Supercars", listOf("supercar", "Ferrari", "Lamborghini", "Porsche 911", "McLaren car"), "supercar"),
            Category("Engines", "Engines", listOf("car engine", "V8 engine", "racing engine", "V12 engine"), "engine"),
            Category("Le Mans", "Le Mans", listOf("24 Hours of Le Mans", "Le Mans Prototype", "endurance racing"), "lemans"),
            Category("Rally", "Rally", listOf("rally car", "World Rally Championship"), "rally"),
            Category("Classic", "Classic", listOf("classic racing car", "vintage race car", "Mille Miglia"), "classiccar"),
            Category("Drift", "Drift", listOf("drifting car", "drift competition"), "drift"),
        )

        private const val UA = "SpeedClock/1.0 (Android clock app; https://github.com/1324Sa)"
        private const val MAX_CACHE = 250
    }

    private val rnd = Random()
    private val pool = ArrayDeque<Item>()
    private val recent = ArrayDeque<String>()
    private val cacheDir = File(ctx.filesDir, "bg_cache").apply { mkdirs() }
    private var lastCats: Set<String> = emptySet()
    private var localList: List<Uri> = emptyList()
    private var localTreeLoaded: String? = null
    private var localIndex = 0

    fun reset() {
        pool.clear()
    }

    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
        pool.clear()
    }

    fun cachedCount(): Int = cacheDir.listFiles { f -> f.name.endsWith(".img") }?.size ?: 0

    fun next(source: Int, cats: Set<String>, tree: String?, w: Int, h: Int): Loaded? {
        val wantLocal = source == SOURCE_LOCAL || (source == SOURCE_BOTH && rnd.nextBoolean())
        if (wantLocal && tree != null) {
            loadLocal(tree, w, h)?.let { return it }
        }
        if (source != SOURCE_LOCAL) {
            if (cats != lastCats) { pool.clear(); lastCats = cats }
            repeat(8) {
                if (pool.isEmpty()) refill(cats)
                val item = pool.removeFirstOrNull() ?: return@repeat
                val f = download(item) ?: return@repeat
                val bmp = decodeFile(f, w, h) ?: return@repeat
                remember(item.url)
                trimCache()
                return Loaded(bmp, item.credit)
            }
            // No internet: rotate through photos downloaded earlier.
            randomCached(w, h)?.let { return it }
        }
        if (tree != null) loadLocal(tree, w, h)?.let { return it }
        return null
    }

    // ---------------- online ----------------

    private fun refill(cats: Set<String>) {
        val chosen = CATEGORIES.filter { it.key in cats }.ifEmpty { CATEGORIES }
        val found = ArrayList<Item>()
        val queries = chosen.flatMap { c -> c.queries }.shuffled(rnd).take(4)
        for (q in queries) {
            val quality = wikiSearch("$q incategory:Quality_images", if (rnd.nextInt(3) == 0) 30 else 0)
            found.addAll(quality)
            if (quality.size < 10) found.addAll(wikiSearch(q, rnd.nextInt(4) * 40))
        }
        if (found.size < 6) {
            // Backup source
            for (c in chosen) {
                repeat(4) {
                    found.add(Item("https://loremflickr.com/1920/1080/${c.flickrTag}?lock=${rnd.nextInt(100000)}",
                        "Flickr (Creative Commons) via LoremFlickr"))
                }
            }
        }
        val seen = HashSet<String>()
        found.filter { it.url !in recent && seen.add(it.url) }
            .shuffled(rnd)
            .forEach { pool.addLast(it) }
    }

    private fun remember(url: String) {
        recent.addLast(url)
        while (recent.size > 300) recent.removeFirst()
    }

    private fun wikiSearch(query: String, offset: Int): List<Item> {
        val out = ArrayList<Item>()
        try {
            val q = URLEncoder.encode("$query filetype:bitmap filew:>1600", "UTF-8")
            val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json" +
                "&generator=search&gsrnamespace=6&gsrlimit=40&gsroffset=$offset&gsrsearch=$q" +
                "&prop=imageinfo&iiprop=url%7Csize%7Cmime%7Cextmetadata" +
                "&iiextmetadatafilter=Artist%7CLicenseShortName&iiurlwidth=1920"
            val text = httpString(url) ?: return out
            val pages = JSONObject(text).optJSONObject("query")?.optJSONObject("pages") ?: return out
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val w = ii.optInt("width")
                val h = ii.optInt("height")
                val mime = ii.optString("mime")
                if (w < 1600 || h <= 0 || w < h * 1.3) continue          // landscape only
                if (mime != "image/jpeg" && mime != "image/png") continue
                val img = ii.optString("thumburl").ifEmpty { ii.optString("url") }
                if (img.isEmpty()) continue
                val meta = ii.optJSONObject("extmetadata")
                val artist = clean(meta?.optJSONObject("Artist")?.optString("value") ?: "")
                val lic = clean(meta?.optJSONObject("LicenseShortName")?.optString("value") ?: "")
                val credit = listOf(artist, lic, "Wikimedia Commons").filter { it.isNotBlank() }.joinToString(" · ")
                out.add(Item(img, credit))
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun clean(html: String): String {
        val s = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace("\n", " ").trim()
        return if (s.length > 50) s.substring(0, 50) + "…" else s
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        return c
    }

    private fun httpString(url: String): String? {
        val c = open(url)
        return try {
            if (c.responseCode !in 200..299) null
            else c.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) { null } finally { c.disconnect() }
    }

    private fun download(item: Item): File? {
        val name = md5(item.url)
        val target = File(cacheDir, "$name.img")
        if (target.exists() && target.length() > 10_000) return target
        val tmp = File(cacheDir, "$name.tmp")
        var c: HttpURLConnection? = null
        try {
            c = open(item.url)
            if (c.responseCode !in 200..299) return null
            val type = c.contentType ?: ""
            if (!type.startsWith("image/")) return null
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() < 10_000) { tmp.delete(); return null }
            tmp.renameTo(target)
            File(cacheDir, "$name.txt").writeText(item.credit)
            return target
        } catch (_: Throwable) {
            tmp.delete()
            return null
        } finally {
            c?.disconnect()
        }
    }

    private fun randomCached(w: Int, h: Int): Loaded? {
        val files = cacheDir.listFiles { f -> f.name.endsWith(".img") } ?: return null
        if (files.isEmpty()) return null
        val f = files[rnd.nextInt(files.size)]
        val bmp = decodeFile(f, w, h) ?: return null
        val creditFile = File(cacheDir, f.name.removeSuffix(".img") + ".txt")
        val credit = if (creditFile.exists()) creditFile.readText() else ""
        return Loaded(bmp, "$credit  (offline)")
    }

    private fun trimCache() {
        val files = cacheDir.listFiles { f -> f.name.endsWith(".img") } ?: return
        if (files.size <= MAX_CACHE) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_CACHE).forEach {
            it.delete()
            File(cacheDir, it.name.removeSuffix(".img") + ".txt").delete()
        }
    }

    // ---------------- local folder ----------------

    private fun loadLocal(tree: String, w: Int, h: Int): Loaded? {
        try {
            if (localTreeLoaded != tree || localList.isEmpty()) {
                localList = listLocal(Uri.parse(tree)).shuffled(rnd)
                localTreeLoaded = tree
                localIndex = 0
            }
            if (localList.isEmpty()) return null
            repeat(3) {
                if (localIndex >= localList.size) { localList = localList.shuffled(rnd); localIndex = 0 }
                val uri = localList[localIndex++]
                val bmp = decodeStream({ ctx.contentResolver.openInputStream(uri) }, w, h)
                if (bmp != null) return Loaded(bmp, "My photos")
            }
        } catch (_: Throwable) {
        }
        return null
    }

    private fun listLocal(tree: Uri): List<Uri> {
        val result = ArrayList<Uri>()
        fun walk(docId: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val cursor = ctx.contentResolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null
            ) ?: return
            cursor.use {
                while (it.moveToNext()) {
                    val id = it.getString(0) ?: continue
                    val mime = it.getString(1) ?: ""
                    if (mime.startsWith("image/")) {
                        result.add(DocumentsContract.buildDocumentUriUsingTree(tree, id))
                    } else if (mime == DocumentsContract.Document.MIME_TYPE_DIR && depth < 2) {
                        walk(id, depth + 1)
                    }
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return result
    }

    // ---------------- decoding ----------------

    private fun decodeFile(f: File, w: Int, h: Int): Bitmap? =
        decodeStream({ f.inputStream() }, w, h)

    private fun decodeStream(opener: () -> InputStream?, w: Int, h: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            opener()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            opener()?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
