package com.saleh.speedclock

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.text.SimpleDateFormat as IcuDateFormat
import android.icu.util.ULocale
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {

    // ---------- fonts & colors ----------
    private data class FontOpt(val name: String, val src: String)

    private val fonts = listOf(
        FontOpt("Orbitron", "fonts/orbitron.ttf"),
        FontOpt("Audiowide", "fonts/audiowide.ttf"),
        FontOpt("Russo One", "fonts/russo_one.ttf"),
        FontOpt("Bebas Neue", "fonts/bebas_neue.ttf"),
        FontOpt("Michroma", "fonts/michroma.ttf"),
        FontOpt("Teko", "fonts/teko.ttf"),
        FontOpt("Rajdhani", "fonts/rajdhani.ttf"),
        FontOpt("Oxanium", "fonts/oxanium.ttf"),
        FontOpt("Tech Mono", "fonts/share_tech_mono.ttf"),
        FontOpt("Bungee", "fonts/bungee.ttf"),
        FontOpt("Monoton", "fonts/monoton.ttf"),
        FontOpt("Cairo", "fonts/cairo.ttf"),
        FontOpt("Thin", "sans-serif-thin"),
        FontOpt("Light", "sans-serif-light"),
        FontOpt("Condensed", "sans-serif-condensed"),
        FontOpt("Black", "sans-serif-black"),
        FontOpt("Serif", "serif"),
        FontOpt("Mono", "monospace"),
    )
    private val typefaces = HashMap<Int, Typeface>()

    private val colorNames = listOf("White", "Gold", "Racing Red", "Cyan", "Lime", "Orange", "Purple", "Silver")
    private val colors = listOf(
        0xFFFFFFFF.toInt(), 0xFFFFD54F.toInt(), 0xFFFF2D2D.toInt(), 0xFF00E5FF.toInt(),
        0xFF76FF03.toInt(), 0xFFFF9100.toInt(), 0xFFE040FB.toInt(), 0xFFB0BEC5.toInt()
    )
    private val accent = 0xFFE10600.toInt()

    // ---------- state ----------
    private lateinit var prefs: Prefs
    private lateinit var repo: ImageRepository
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val rnd = Random()

    private lateinit var root: FrameLayout
    private lateinit var bgContainer: FrameLayout
    private lateinit var bgA: ImageView
    private lateinit var bgB: ImageView
    private var frontIsA = false
    private val kenBurns = HashMap<ImageView, Animator>()
    private lateinit var scrim: View
    private lateinit var clockBox: LinearLayout
    private lateinit var hoursTv: TextView
    private lateinit var colonTv: TextView
    private lateinit var minutesTv: TextView
    private lateinit var secondsTv: TextView
    private lateinit var ampmTv: TextView
    private lateinit var sideCol: LinearLayout
    private lateinit var dateTv: TextView
    private lateinit var hijriTv: TextView
    private lateinit var creditTv: TextView
    private lateinit var hintTv: TextView
    private lateinit var progressLine: View
    private var progressAnim: Animator? = null
    private var panel: View? = null

    private var lastHours = ""
    private var lastMinutes = ""
    private var lastMinuteOfDay = -1
    private var busy = false
    private var prepared: ImageRepository.Loaded? = null
    private var running = false

    // ---------- lifecycle ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = Prefs(this)
        repo = ImageRepository(applicationContext)
        buildUi()
        setContentView(root)
        hideSystemUi()
        applyStyle()
        introAnimation()
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        running = true
        handler.removeCallbacks(tick)
        handler.post(tick)
        restartBackground()
    }

    override fun onPause() {
        super.onPause()
        running = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(bgRunnable)
        progressAnim?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (panel != null) closePanel() else super.onBackPressed()
    }

    private fun hideSystemUi() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }

    // ---------- helpers ----------
    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun dpi(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fontAt(index: Int): Typeface {
        val i = index.coerceIn(0, fonts.size - 1)
        return typefaces.getOrPut(i) {
            val src = fonts[i].src
            try {
                if (src.startsWith("fonts/")) Typeface.createFromAsset(assets, src)
                else Typeface.create(src, Typeface.NORMAL)
            } catch (_: Throwable) {
                Typeface.DEFAULT
            }
        }
    }

    private fun clockText(size: Float): TextView = TextView(this).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        includeFontPadding = false
        gravity = Gravity.CENTER
    }

    // ---------- UI ----------
    private fun buildUi() {
        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF0B0D12.toInt(), 0xFF1A0505.toInt(), 0xFF050608.toInt())
        )

        bgContainer = FrameLayout(this)
        bgA = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        bgB = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        bgContainer.addView(bgA, FrameLayout.LayoutParams(-1, -1))
        bgContainer.addView(bgB, FrameLayout.LayoutParams(-1, -1))
        root.addView(bgContainer, FrameLayout.LayoutParams(-1, -1))

        scrim = View(this)
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        // Clock
        clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        hoursTv = clockText(120f)
        colonTv = clockText(120f).apply { text = ":" }
        minutesTv = clockText(120f)
        sideCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START or Gravity.BOTTOM
        }
        ampmTv = clockText(24f)
        secondsTv = clockText(40f)
        sideCol.addView(ampmTv, LinearLayout.LayoutParams(-2, -2))
        sideCol.addView(secondsTv, LinearLayout.LayoutParams(-2, -2))
        timeRow.addView(hoursTv, LinearLayout.LayoutParams(-2, -2))
        timeRow.addView(colonTv, LinearLayout.LayoutParams(-2, -2))
        timeRow.addView(minutesTv, LinearLayout.LayoutParams(-2, -2))
        timeRow.addView(sideCol, LinearLayout.LayoutParams(-2, -2).apply {
            leftMargin = dpi(10); bottomMargin = dpi(12)
        })
        clockBox.addView(timeRow, LinearLayout.LayoutParams(-2, -2))

        dateTv = clockText(26f)
        hijriTv = clockText(20f).apply { alpha = 0.85f }
        clockBox.addView(dateTv, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(6) })
        clockBox.addView(hijriTv, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(2) })
        root.addView(clockBox, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        // Photo credit
        creditTv = TextView(this).apply {
            setTextColor(0xCCFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
            maxLines = 1
        }
        root.addView(creditTv, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = dpi(14); bottomMargin = dpi(10)
        })

        // Countdown bar to the next photo
        progressLine = View(this).apply { setBackgroundColor(accent); pivotX = 0f; scaleX = 0f }
        root.addView(progressLine, FrameLayout.LayoutParams(-1, dpi(3), Gravity.BOTTOM))

        hintTv = TextView(this).apply {
            text = "Tap for settings  ·  Swipe for next photo"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dpi(16), dpi(8), dpi(16), dpi(8))
            background = GradientDrawable().apply { cornerRadius = dp(20f); setColor(0x99000000.toInt()) }
        }
        root.addView(hintTv, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dpi(16)
        })
        handler.postDelayed({ hintTv.animate().alpha(0f).setDuration(800).start() }, 5000)

        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (panel != null) closePanel() else openPanel()
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) > abs(vy) && abs(vx) > 600) {
                    nextPhotoNow(); return true
                }
                return false
            }
        })
        root.setOnTouchListener { _, ev -> gestures.onTouchEvent(ev) }
    }

    private fun introAnimation() {
        clockBox.alpha = 0f
        clockBox.translationY = dp(40f)
        clockBox.animate().alpha(1f).translationY(0f).setDuration(1100)
            .setInterpolator(DecelerateInterpolator(2f)).setStartDelay(200).start()
    }

    /** Applies all appearance settings to the clock. */
    private fun applyStyle() {
        val tf = fontAt(prefs.timeFont)
        val df = fontAt(prefs.dateFont)
        val tc = colors.getOrElse(prefs.timeColor) { Color.WHITE }
        val dc = colors.getOrElse(prefs.dateColor) { Color.WHITE }
        val ts = prefs.timeSize.toFloat()
        val ds = prefs.dateSize.toFloat()

        for (tv in listOf(hoursTv, colonTv, minutesTv, secondsTv, ampmTv)) {
            tv.typeface = tf
            tv.setTextColor(tc)
            if (prefs.glow) tv.setShadowLayer(dp(14f), 0f, 0f, tc)
            else tv.setShadowLayer(dp(6f), 0f, dp(2f), 0xAA000000.toInt())
        }
        for (tv in listOf(dateTv, hijriTv)) {
            tv.typeface = df
            tv.setTextColor(dc)
            if (prefs.glow) tv.setShadowLayer(dp(10f), 0f, 0f, dc)
            else tv.setShadowLayer(dp(5f), 0f, dp(1.5f), 0xAA000000.toInt())
        }
        hoursTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ts)
        colonTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ts)
        minutesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ts)
        secondsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ts * 0.34f)
        ampmTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ts * 0.2f)
        dateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ds)
        hijriTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ds * 0.78f)

        secondsTv.visibility = if (prefs.showSeconds) View.VISIBLE else View.GONE
        ampmTv.visibility = if (prefs.use24h) View.GONE else View.VISIBLE
        hijriTv.visibility = if (prefs.showHijri) View.VISIBLE else View.GONE
        if (!prefs.blinkColon) colonTv.alpha = 1f

        scrim.setBackgroundColor(Color.argb((prefs.dim * 2.55f).toInt().coerceIn(0, 230), 0, 0, 0))
        creditTv.visibility = if (prefs.showCredits) View.VISIBLE else View.INVISIBLE
        progressLine.visibility = if (prefs.progressBar) View.VISIBLE else View.INVISIBLE

        val lp = clockBox.layoutParams as FrameLayout.LayoutParams
        val m = dpi(28)
        lp.setMargins(m, m, m, m)
        lp.gravity = when (prefs.position) {
            1 -> Gravity.BOTTOM or Gravity.START
            2 -> Gravity.BOTTOM or Gravity.END
            3 -> Gravity.TOP or Gravity.START
            else -> Gravity.CENTER
        }
        clockBox.gravity = when (prefs.position) {
            1, 3 -> Gravity.START
            2 -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
        clockBox.layoutParams = lp

        // force text refresh in new format
        lastHours = ""; lastMinutes = ""
        updateClock(false)
    }

    // ---------- clock ----------
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            updateClock(true)
            val now = System.currentTimeMillis()
            handler.postDelayed(this, 1000 - (now % 1000) + 10)
        }
    }

    private fun updateClock(animate: Boolean) {
        val cal = Calendar.getInstance()
        val h24 = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        val arabic = prefs.arabicDate

        val hours = if (prefs.use24h) String.format(Locale.US, "%02d", h24)
        else ((h24 + 11) % 12 + 1).toString()
        val minutes = String.format(Locale.US, "%02d", min)

        if (hours != lastHours) {
            if (animate && lastHours.isNotEmpty()) animateChange(hoursTv, hours) else hoursTv.text = hours
            lastHours = hours
        }
        if (minutes != lastMinutes) {
            if (animate && lastMinutes.isNotEmpty()) animateChange(minutesTv, minutes) else minutesTv.text = minutes
            lastMinutes = minutes
        }
        secondsTv.text = String.format(Locale.US, "%02d", sec)
        ampmTv.text = if (h24 < 12) (if (arabic) "ص" else "AM") else (if (arabic) "م" else "PM")

        if (animate && prefs.animations && prefs.showSeconds) {
            secondsTv.scaleX = 1.18f; secondsTv.scaleY = 1.18f
            secondsTv.animate().scaleX(1f).scaleY(1f).setDuration(350)
                .setInterpolator(DecelerateInterpolator()).start()
        }
        if (prefs.blinkColon) {
            colonTv.animate().alpha(if (sec % 2 == 0) 1f else 0.25f).setDuration(300).start()
        }

        // Date lines
        val date = Date()
        val dateStr = if (arabic) SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(date)
        else SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(date)
        if (dateTv.text.toString() != dateStr) dateTv.text = dateStr
        if (prefs.showHijri) {
            val hijri = try {
                if (arabic) IcuDateFormat("d MMMM y", ULocale("ar_SA@calendar=islamic-umalqura")).format(date) + " هـ"
                else IcuDateFormat("d MMMM y", ULocale("en@calendar=islamic-umalqura")).format(date) + " AH"
            } catch (_: Throwable) { "" }
            if (hijriTv.text.toString() != hijri) hijriTv.text = hijri
        }

        // Every minute, nudge the clock a few pixels so the screen doesn't burn in.
        val minuteOfDay = h24 * 60 + min
        if (animate && minuteOfDay != lastMinuteOfDay && lastMinuteOfDay != -1) {
            clockBox.animate().translationX(dp((rnd.nextInt(25) - 12).toFloat()))
                .translationY(dp((rnd.nextInt(17) - 8).toFloat()))
                .setDuration(2000).setInterpolator(AccelerateDecelerateInterpolator()).start()
        }
        lastMinuteOfDay = minuteOfDay
    }

    /** Digit change animation: 0 Fade, 1 Slide, 2 Flip, 3 Zoom */
    private fun animateChange(tv: TextView, newText: String) {
        if (!prefs.animations) { tv.text = newText; return }
        tv.animate().cancel()
        tv.alpha = 1f; tv.translationY = 0f; tv.rotationX = 0f; tv.scaleX = 1f; tv.scaleY = 1f
        when (prefs.animStyle) {
            0 -> tv.animate().alpha(0f).setDuration(250).setInterpolator(AccelerateInterpolator()).withEndAction {
                tv.text = newText
                tv.animate().alpha(1f).setDuration(350).setInterpolator(DecelerateInterpolator()).start()
            }.start()
            1 -> {
                val d = max(tv.height, dpi(40)) * 0.6f
                tv.animate().translationY(-d).alpha(0f).setDuration(240).setInterpolator(AccelerateInterpolator()).withEndAction {
                    tv.text = newText
                    tv.translationY = d
                    tv.animate().translationY(0f).alpha(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.4f)).start()
                }.start()
            }
            2 -> {
                tv.cameraDistance = dp(8000f)
                tv.animate().rotationX(90f).setDuration(220).setInterpolator(AccelerateInterpolator()).withEndAction {
                    tv.text = newText
                    tv.rotationX = -90f
                    tv.animate().rotationX(0f).setDuration(380).setInterpolator(OvershootInterpolator(1.1f)).start()
                }.start()
            }
            else -> tv.animate().scaleX(0.5f).scaleY(0.5f).alpha(0f).setDuration(220).setInterpolator(AccelerateInterpolator()).withEndAction {
                tv.text = newText
                tv.scaleX = 1.35f; tv.scaleY = 1.35f
                tv.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.5f)).start()
            }.start()
        }
    }

    // ---------- background photos ----------
    private val bgRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val p = prepared
            if (p != null) {
                prepared = null
                showBackground(p)
                prefetch()
            } else {
                fetchAndShow()
            }
            startProgress()
            handler.postDelayed(this, prefs.intervalSec * 1000L)
        }
    }

    private fun restartBackground() {
        handler.removeCallbacks(bgRunnable)
        handler.post(bgRunnable)
    }

    private fun nextPhotoNow() {
        restartBackground()
    }

    private fun screenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val w = max(dm.widthPixels, dm.heightPixels)
        val h = min(dm.widthPixels, dm.heightPixels)
        return Pair(w, h)
    }

    private fun load(done: (ImageRepository.Loaded?) -> Unit) {
        if (busy) return
        busy = true
        val (w, h) = screenSize()
        val source = prefs.source
        val cats = prefs.categories
        val tree = prefs.localTree
        try {
            executor.execute {
                val res = try { repo.next(source, cats, tree, w, h) } catch (_: Throwable) { null }
                handler.post {
                    busy = false
                    if (!isFinishing) done(res)
                }
            }
        } catch (_: Throwable) {
            busy = false
        }
    }

    private fun fetchAndShow() {
        if (busy) return
        if (bgA.drawable == null && bgB.drawable == null) creditTv.text = "Loading photos…"
        load { res ->
            if (res != null) { showBackground(res); prefetch() }
            else if (bgA.drawable == null && bgB.drawable == null) {
                creditTv.text = "No photos yet — check the internet, or pick your own folder in settings"
            }
        }
    }

    private fun prefetch() {
        load { res -> if (res != null) prepared = res }
    }

    private fun showBackground(res: ImageRepository.Loaded) {
        val incoming = if (frontIsA) bgB else bgA
        val outgoing = if (frontIsA) bgA else bgB
        frontIsA = !frontIsA

        kenBurns[incoming]?.cancel()
        incoming.animate().cancel()
        incoming.setImageBitmap(res.bitmap)
        incoming.scaleX = 1f; incoming.scaleY = 1f
        incoming.translationX = 0f; incoming.translationY = 0f
        incoming.alpha = 0f
        incoming.bringToFront()

        val fade = ObjectAnimator.ofFloat(incoming, View.ALPHA, 0f, 1f).apply {
            duration = 1600
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (incoming.alpha >= 0.99f) {
                        kenBurns[outgoing]?.cancel()
                        outgoing.setImageDrawable(null)
                        outgoing.alpha = 0f
                    }
                }
            })
        }
        fade.start()

        if (prefs.kenBurns) {
            val zoomIn = rnd.nextBoolean()
            val s0 = if (zoomIn) 1.0f else 1.15f
            val s1 = if (zoomIn) 1.15f else 1.0f
            val tx = dp((rnd.nextInt(61) - 30).toFloat())
            val ty = dp((rnd.nextInt(31) - 15).toFloat())
            val kb = ObjectAnimator.ofPropertyValuesHolder(
                incoming,
                PropertyValuesHolder.ofFloat(View.SCALE_X, s0, s1),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, s0, s1),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, 0f, tx),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, ty)
            ).apply {
                duration = prefs.intervalSec * 1000L + 2500
                interpolator = LinearInterpolator()
            }
            kenBurns[incoming] = kb
            kb.start()
        }

        creditTv.animate().alpha(0f).setDuration(300).withEndAction {
            creditTv.text = if (res.credit.isNotBlank()) "📷 ${res.credit}" else ""
            creditTv.animate().alpha(1f).setDuration(500).start()
        }.start()
    }

    private fun startProgress() {
        progressAnim?.cancel()
        if (!prefs.progressBar) return
        progressLine.scaleX = 0f
        progressAnim = ObjectAnimator.ofFloat(progressLine, View.SCALE_X, 0f, 1f).apply {
            duration = prefs.intervalSec * 1000L
            interpolator = LinearInterpolator()
            start()
        }
    }

    // ---------- settings panel ----------
    private fun openPanel() {
        if (panel != null) return
        val (sw, _) = screenSize()
        val width = min(dpi(430), (sw * 0.5f).toInt())

        val scroll = ScrollView(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xE60A0C10.toInt(), 0xF20A0C10.toInt())
            )
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(18), dpi(16), dpi(18), dpi(24))
        }
        scroll.addView(col)

        // Header
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "SPEED CLOCK"
            typeface = fontAt(0)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            letterSpacing = 0.1f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setPadding(dpi(12), dpi(4), dpi(4), dpi(4))
            setOnClickListener { closePanel() }
        })
        col.addView(header)

        section(col, "Time font")
        col.addView(chipRow(fonts.map { it.name }, { setOf(prefs.timeFont) }, true) { prefs.timeFont = it; applyStyle() })
        section(col, "Date font")
        col.addView(chipRow(fonts.map { it.name }, { setOf(prefs.dateFont) }, true) { prefs.dateFont = it; applyStyle() })

        section(col, "Time color")
        col.addView(chipRow(colorNames, { setOf(prefs.timeColor) }, false, colors) { prefs.timeColor = it; applyStyle() })
        section(col, "Date color")
        col.addView(chipRow(colorNames, { setOf(prefs.dateColor) }, false, colors) { prefs.dateColor = it; applyStyle() })

        section(col, "Sizes")
        col.addView(slider("Time size", 60, 220, prefs.timeSize) { prefs.timeSize = it; applyStyle() })
        col.addView(slider("Date size", 12, 56, prefs.dateSize) { prefs.dateSize = it; applyStyle() })

        section(col, "Digit animation")
        col.addView(chipRow(listOf("Fade", "Slide", "Flip", "Zoom"), { setOf(prefs.animStyle) }, false) {
            prefs.animStyle = it
            animateChange(minutesTv, minutesTv.text.toString())
        })

        section(col, "Clock position")
        col.addView(chipRow(listOf("Center", "Bottom left", "Bottom right", "Top left"), { setOf(prefs.position) }, false) {
            prefs.position = it; applyStyle()
        })

        section(col, "Display")
        col.addView(toggle("24-hour time", { prefs.use24h }) { prefs.use24h = it; applyStyle() })
        col.addView(toggle("Show seconds", { prefs.showSeconds }) { prefs.showSeconds = it; applyStyle() })
        col.addView(toggle("Hijri date (Umm Al-Qura)", { prefs.showHijri }) { prefs.showHijri = it; applyStyle() })
        col.addView(toggle("Arabic date (التاريخ بالعربي)", { prefs.arabicDate }) { prefs.arabicDate = it; applyStyle() })
        col.addView(toggle("Blinking colon", { prefs.blinkColon }) { prefs.blinkColon = it; applyStyle() })
        col.addView(toggle("Animations", { prefs.animations }) { prefs.animations = it; applyStyle() })
        col.addView(toggle("Neon glow", { prefs.glow }) { prefs.glow = it; applyStyle() })

        section(col, "Photos")
        col.addView(slider("Darken photos", 0, 80, prefs.dim) { prefs.dim = it; applyStyle() })
        col.addView(sub("Change photo every"))
        col.addView(chipRow(Prefs.INTERVAL_LABELS, { setOf(prefs.intervalIndex) }, false) {
            prefs.intervalIndex = it; restartBackground()
        })
        col.addView(sub("Photo source"))
        col.addView(chipRow(listOf("Online gallery", "My photos", "Both"), { setOf(prefs.source) }, false) {
            if (it != ImageRepository.SOURCE_ONLINE && prefs.localTree == null) pickFolder()
            prefs.source = it; prepared = null; restartBackground()
        })
        col.addView(sub("Gallery categories"))
        val cats = ImageRepository.CATEGORIES
        col.addView(chipRow(cats.map { it.label }, {
            cats.indices.filter { cats[it].key in prefs.categories }.toSet()
        }, false) { i ->
            val set = prefs.categories.toMutableSet()
            val k = cats[i].key
            if (k in set) { if (set.size > 1) set.remove(k) } else set.add(k)
            prefs.categories = set
            prepared = null
        })
        col.addView(toggle("Slow zoom motion (Ken Burns)", { prefs.kenBurns }) { prefs.kenBurns = it })
        col.addView(toggle("Countdown bar", { prefs.progressBar }) { prefs.progressBar = it; applyStyle(); startProgress() })
        col.addView(toggle("Photo credits", { prefs.showCredits }) { prefs.showCredits = it; applyStyle() })

        col.addView(button("📁  Choose my photo folder") { pickFolder() })
        col.addView(button("⏭  Next photo now") { prepared = null; nextPhotoNow() })
        col.addView(button("🗑  Clear downloaded photos") {
            executor.execute { repo.clearCache() }
            Toast.makeText(this, "Downloaded photos cleared", Toast.LENGTH_SHORT).show()
        })
        col.addView(TextView(this).apply {
            text = "Photos: Wikimedia Commons (free licences) · Screen stays on while the app is open"
            setTextColor(0x88FFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dpi(14), 0, 0)
        })

        root.addView(scroll, FrameLayout.LayoutParams(width, -1, Gravity.END))
        scroll.translationX = width.toFloat()
        scroll.animate().translationX(0f).setDuration(320).setInterpolator(DecelerateInterpolator(2f)).start()
        panel = scroll
    }

    private fun closePanel() {
        val p = panel ?: return
        panel = null
        p.animate().translationX(p.width.toFloat()).setDuration(260)
            .setInterpolator(AccelerateInterpolator()).withEndAction { root.removeView(p) }.start()
        hideSystemUi()
    }

    private fun section(col: LinearLayout, title: String) {
        col.addView(TextView(this).apply {
            text = title.uppercase(Locale.ENGLISH)
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dpi(18), 0, dpi(6))
        })
    }

    private fun sub(title: String): View = TextView(this).apply {
        text = title
        setTextColor(0xCCFFFFFF.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, dpi(10), 0, dpi(4))
    }

    private fun chipRow(
        options: List<String>,
        selected: () -> Set<Int>,
        useFonts: Boolean,
        textColors: List<Int>? = null,
        onClick: (Int) -> Unit
    ): View {
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = ArrayList<TextView>()
        fun refresh() {
            val sel = selected()
            chips.forEachIndexed { i, c ->
                val on = i in sel
                c.background = GradientDrawable().apply {
                    cornerRadius = dp(18f)
                    setColor(if (on) accent else 0x22FFFFFF)
                    setStroke(dpi(1), if (on) accent else 0x44FFFFFF)
                }
            }
        }
        options.forEachIndexed { i, label ->
            val c = TextView(this).apply {
                text = label
                setTextColor(textColors?.getOrNull(i) ?: Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (useFonts) 15f else 13f)
                setPadding(dpi(14), dpi(7), dpi(14), dpi(7))
                if (useFonts) typeface = fontAt(i)
                setOnClickListener { onClick(i); refresh() }
            }
            chips.add(c)
            row.addView(c, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dpi(8) })
        }
        refresh()
        hs.addView(row)
        return hs
    }

    private fun toggle(label: String, getV: () -> Boolean, setV: (Boolean) -> Unit): View =
        Switch(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isChecked = getV()
            setPadding(0, dpi(6), 0, dpi(6))
            setOnCheckedChangeListener { _, checked -> setV(checked) }
        }

    private fun slider(label: String, minV: Int, maxV: Int, value: Int, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "$label: $value"
            setTextColor(0xDDFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        val bar = SeekBar(this).apply {
            max = maxV - minV
            progress = (value - minV).coerceIn(0, maxV - minV)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val v = p + minV
                    title.text = "$label: $v"
                    onChange(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(title)
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        box.setPadding(0, dpi(4), 0, dpi(4))
        return box
    }

    private fun button(label: String, onClick: () -> Unit): View = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(16), dpi(12), dpi(16), dpi(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(12f)
            setColor(0x22FFFFFF)
            setStroke(dpi(1), 0x33FFFFFF)
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(10) }
        setOnClickListener { onClick() }
    }

    // ---------- folder picker ----------
    private fun pickFolder() {
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            startActivityForResult(i, REQ_FOLDER)
        } catch (_: Throwable) {
            Toast.makeText(this, "Folder picker not available on this phone", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FOLDER || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Throwable) {
        }
        prefs.localTree = uri.toString()
        if (prefs.source == ImageRepository.SOURCE_ONLINE) prefs.source = ImageRepository.SOURCE_BOTH
        prepared = null
        Toast.makeText(this, "Photo folder selected", Toast.LENGTH_SHORT).show()
        if (panel != null) { closePanel() }
    }

    companion object {
        private const val REQ_FOLDER = 42
    }
}
