# Aero

A free, premium-feeling Android **weather app** — the third in the family with [Volta](https://github.com/bala-t31/Volta) and [Flux](https://github.com/bala-t31/Flux).
Kotlin + Jetpack Compose, minSdk 26. iOS 26 Liquid Glass–style design, crisp haptics, no ads, no account.

| Area | What it does |
|---|---|
| **Now** | Living sky background (rain on the glass, clouds, stars, lightning), big temperature, one-line advice (umbrella / mask / sunscreen), rain in the next 2 hours, a draggable 24-hour scrubber with haptic ticks, coming days, AQI, sun & moon arc, details grid |
| **10-Day** | Range-bar forecast, rain chances, highs and lows; tap a day for hour-by-hour |
| **Radar** | RainViewer radar over a CARTO map — past hour, play/scrub, pinch to zoom (to level 7) |
| **Diary** | Quietly records each day's weather; a year of history is filled in from the Open-Meteo archive. Calendar, month stats, this day last year, records |
| **Places** | Current location + saved cities, swipe between them |
| **Alerts** | Rain soon, heavy rain, storms, heat, bad air, morning summary — each with its own switch, with cool-downs so it never nags |
| **Everywhere** | Resizable home-screen widget (S / M / L), standby clock, light/dark, 7 accents, units, Drive backup |

Data: [Open-Meteo](https://open-meteo.com) (forecast, air quality, archive, geocoding — CC BY 4.0), [RainViewer](https://www.rainviewer.com) (radar), © OpenStreetMap contributors © CARTO (map).

## Shipping an update

1. Bump `VERSION`, update `RELEASE_NOTES.md`, push to `main` (CI compiles it).
2. Push `main` to the `release` branch → GitHub Actions builds the signed APK and publishes release `vX.Y.Z`.
3. Installed copies check GitHub Releases, pop up "Aero X.Y.Z is here" and update themselves.

Repo secrets: `KEYSTORE_BASE64` (base64 of the release .jks) and `KEYSTORE_PASSWORD` (alias `aero`).

Made by Tanmoy — [@bala_t31](https://www.instagram.com/bala_t31/).
