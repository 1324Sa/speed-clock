# Speed Clock

Landscape always-on clock for Android with a rotating background of professional
car, engine and motorsport photos (changes every 30 seconds by default).

## Features
- Big landscape clock: hours, minutes, seconds, AM/PM, Gregorian date + Hijri (Umm Al-Qura) date
- Screen stays on while the app is open; full-screen, no status bar
- Background photo changes every 10s / 15s / **30s** / 1 / 2 / 5 min with crossfade and slow zoom (Ken Burns)
- Photo gallery categories: Formula 1, Racing, Supercars, Engines, Le Mans, Rally, Classic, Drift
  (professional photos from Wikimedia Commons, Quality Images first; LoremFlickr as backup)
- Downloaded photos are cached (up to 250) so the gallery keeps rotating offline
- Use your own photo folder instead of, or mixed with, the online gallery
- 18 fonts for time and date (Orbitron, Audiowide, Russo One, Bebas Neue, Michroma, Teko, ...)
- 8 colours, size sliders, neon glow, 4 digit animations (Fade, Slide, Flip, Zoom), blinking colon
- Clock position (center / corners), darken-photo slider, countdown bar, photo credits
- Arabic date option
- Small automatic shift every minute to protect the screen from burn-in

## Controls
- **Tap** the screen: open / close settings
- **Swipe** left or right: next photo now

## Building the APK (GitHub Actions)
Push this folder to a GitHub repo. The workflow in `.github/workflows/build.yml`
builds the APK automatically and publishes it on the repo's **Releases** page
(also available under Actions → the run → Artifacts).
