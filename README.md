# Personal Launcher Mobile

Independent Android phone launcher with the Personal Launcher theme family. The TV project, package, helpers and device settings remain separate.

## First development build

- Portrait Home and searchable all-apps grid, using recycled views and background app/icon loading.
- Saved Home favourites, four-app dock, add/remove and move-earlier/later controls. Long-press an app to edit it.
- Home app folders: long-press a Home app → **Move to folder…** → **New folder** (or an existing folder). The folder shows a 2×2 preview of its apps as one tile; tap it to open a sheet with its apps (tap opens, long-press moves/reorders/removes), plus rename, delete (apps return to Home) and folder reordering. Folders keep the current theme's icon corner, plate and label styling.
- TV Glass, Classic, Dune Loom, Pearl Current, Cobalt Rail, Sage Fold, Pine Mist, Amber Night and iPhone Glass.
- Per-theme intensity, transparency, font, accent, columns and icon corners; theme reset affects only that appearance.
- Local photo wallpaper via Android's document picker, decoded off the UI thread with a 2048px bound. Shared wallpaper and app ordering survive theme changes.
- White clock/date with shadow. Swipe up on Home to open apps, swipe down to open the panel; child scrolling is preserved when the grid can scroll. Explicit icon buttons are also available.
- Built-in Home widget: a glass card with the live clock, date and live weather. Weather comes from Open-Meteo (free, no key) for the phone's current coarse location — or from the Google Weather API when the user pastes his own Google key in Launcher settings ("Google Weather API key", stored on the phone only, never in the app); it needs INTERNET and the user-approved ACCESS_COARSE_LOCATION permission (coarse only — no fine location, no continuous or background tracking, coordinates are never stored and go only to the weather service for that one request). If location is denied, off or unavailable, the widget falls back to Okara (30.81, 73.45) and says so on the widget; offline it shows the last cached reading, or no weather line at all. The weather panel shows the real place name (free keyless Nominatim reverse lookup, cached on the device with a coarse ~2 km grid reference); with no name it says "Current location". No weather data is logged or uploaded anywhere else.
- Home-screen widget pack: **10 home-screen widgets** (Analog Clock, Analog Clock Dark, Analog Clock + Weather, Digital Clock + Weather, Digital Clock, Weather, Analog Clock + Date, Big Clock + Weather, Mechanical Clock, Clock + Weather) — real Android home-screen widgets, so they work on the phone's default launcher (Vivo Home / OriginOS) and this app does not need to be the default Home. Glass cards with real analog clocks (our own dial and hands, hour/minute plus an orange second hand), big digital digits, the date and detailed Open-Meteo weather (feels-like, high/low, humidity, wind, rain chance, sunrise/sunset). Tap a weather widget to open the full Weather screen; tap a clock widget to open the app; see "Home-screen widget pack" below.
- App Library: inside the drawer, "App Library" groups every app by the first letter of its label (A–Z sections, then "#"). Android exposes no reliable per-app category, so this is a label-initial grouping, not a store category. Search ("Search apps") filters the same apps either way.
- Control Center: the Personal Panel now has a larger time header (56sp) with a "Control Center" subtitle, fully rounded 28dp toggle cards (Wi-Fi, Bluetooth, Display, Swipe access) and rounded 20dp notification cards; the full-height vertical brightness/volume capsules are unchanged. It still does **not** replace the Android system shade — see "Setup and permissions".
- Themed notification panel with real notifications, open/dismiss/clear-dismissible, app-provided actions and free-text replies where supported.
- Full-height brightness and volume capsules. System brightness requires optional user-approved Modify system settings access; dragging brightness selects manual brightness. Wi-Fi, Bluetooth and display buttons open the appropriate Android settings screens.
- Optional **Personal Panel** Quick Settings tile opens the panel while another app is active, without routing through Home.
- Supported Android default-Home role request. Android 16 system/keyboard/cutout insets keep controls clear of gestures.

## Setup and permissions

Open Launcher settings → Set as default Home, and approve Android's chooser. Notification access is optional: Launcher settings → Notification access. Notifications remain in memory; there is no telemetry, account login, notification-content logging or notification database. INTERNET is used for weather (Open-Meteo by default, or the Google Weather API when the user pastes his own key in Launcher settings → "Google Weather API key" — the key stays on the phone only, never in the app or the repo; a Google refresh uses 3 calls and falls back to Open-Meteo when the key, quota or network fails; a standard Google key needs billing attached in the Cloud project, 10,000 calls a month free, and a Maps Demo Key works without billing for a trial) and for city/place lookup. Location access is optional and coarse-only: allow it when Home or the Weather screen asks; deny it and weather falls back to Okara. Grant it later from Launcher settings → Weather location, which opens Android's app settings. The app does not continuously track location or send it to Personal Launcher servers. Weather requests send coarse coordinates to the selected weather provider; a coarse ~2 km grid reference is kept locally for its place-name cache. To transfer a rounded location to the TV, explicitly open the Weather screen's TV-sharing action, copy its short code, and enter it in the TV's Weather city settings. A home-screen widget cannot request runtime permission itself; tap it once to open Weather and approve the Android prompt.

To use the panel outside Home, edit Android's Quick Settings tiles and add **Personal Panel**. This tile opens our Activity; it does **not** replace the system notification shade or claim the top-edge gesture in other apps. Notification content is not shown while the phone is locked. Android may redact sensitive content, restrict actions or disconnect the listener. Work-profile/device policy restrictions remain in force.

No root or ADB helper is required. Core Home, tile and notifications do not require accessibility access. Optional **Personal Panel edge swipe** uses a user-enabled AccessibilityService to draw a small touch handle just below the top-right status bar over apps; it does not retrieve window content, inspect text, filter keys or trigger actions without a handle gesture. Android’s reserved top-edge gesture retains access to its native shade; the visible handle is an alternate entry gesture. Disable the service in launcher settings or Android Accessibility settings. OriginOS behavior must be tested on the phone. The app does not disable Vivo Home, SystemUI, keyguard or permission controllers. Protected permission dialogs, biometric/PIN UI, Recents and the native shade remain Android/OriginOS features.

## Build in Android Studio

Open this repository's root directory. Use JDK 17, SDK platform 36 and Gradle 8.13 (AGP 8.13.2). Minimum Android version is 9 / API 28; target SDK is 36. Package: `com.sadique.launcher.mobile`, separate from the TV package. Display version stays **7.0**; internal versionCode is **15** for this independent app.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Windows: use `gradlew.bat` with the same tasks. GitHub Actions uploads **PersonalLauncherMobile-dev-N** under the workflow's Artifacts section. The ZIP contains `app-debug.apk`, unit-test results and lint report. The repository is public, so artifacts can be downloaded from the workflow run page.

Development APKs use the runner's debug key and may have a different certificate on later builds. They are for first testing, not a production auto-update channel. The `Mobile launcher checks` workflow runs tests, lint, APK builds and Android 16 panel-routing checks; successful main builds publish a signed APK and its version/checksum metadata in GitHub Releases using the repository's protected signing secrets. The app checks GitHub Releases about every 12 hours while it is opened, and Settings also has a manual update check. It downloads only a newer matching package, verifies the APK SHA-256, and hands it to Android's package installer. Android requires the user to confirm each installation; the app cannot update silently. Updates require the same signing certificate. No signing key is committed or generated into the source tree.

## Device validation still required

Intended first test device reports Android 16, OriginOS 6, 1080×2400, gesture navigation. Physical phone access is through the owner's Windows ADB session, not this build environment. CI cannot verify OriginOS Home/Back/Recents animations, notification delivery while idle, direct reply behavior, media-volume restrictions, image-provider availability or battery-management behavior. Test each on the real phone.

## Remaining mobile work

This is the installable foundation, not feature parity with the TV launcher or OriginOS. The built-in Home widget (clock/date/weather), ten home-screen widgets, GitHub release update checks and the label-initial App Library and Home app folders are implemented; drag-and-drop, additional Home pages and Daily Bing remain future work. Hosting other apps' widgets (AppWidgetHost) is future work — the Home widget is built-in only. Phone-specific shapes and glass rendering will be refined after on-device feedback; several themes currently share the same card geometry. Global replacement of Android system UI is not promised.

## Panel return-path regression

Tile launches use a temporary task with no Home affinity. Close removes only that task and reveals the app underneath. Opening the panel from Home stays inside Home and Close returns to Home. Android 16 emulator instrumentation checks both paths against real task IDs and window focus; the debug-only underlay activity is excluded from release APKs. Physical OriginOS retesting is still required.

## iPhone Glass theme

The ninth theme, **iPhone Glass** (dark navy gradient, iOS system-blue accent), restyles the existing Home and panel without adding new screens:

- Squircle app-icon plates: the icon corner is capped at 18dp on the 58dp icon, so icons stay squircle even when the panel corner radius is raised. Other themes use the panel radius for icons, unchanged.
- Glass pill dock: the 4-app dock is a full pill (44dp corner radius) with the theme glass bevel. Other themes keep their panel-radius dock, unchanged.
- Control Center style panel: the Personal Panel keeps its rounded toggle cards (Wi-Fi, Bluetooth, Display, Swipe access) and its full-height vertical brightness/volume capsules; only the palette and corner geometry change with the theme.
- Home clock and date stay white with shadow, exactly as in the other themes.

What iPhone Glass does **not** do: it is a Home/panel theme, not an iPhone. There is no lock screen and no Face ID unlock — an Android launcher cannot replace the lock screen; Android owns the keyguard, PIN/biometric UI, Recents and the system shade. Calculator, Messages, Photos and other apps are not built into the launcher; tapping their icons opens the phone's own apps, with their own Android icons. App icons keep their Android artwork; only the squircle plate behind them is themed.

## Home widget, App Library and Control Center

What this build adds, and what it deliberately does not:

- Home widget: built-in only — live clock, date and Open-Meteo weather for the current coarse location, Okara fallback when location is unavailable. No live weather without INTERNET; no fine location; no tracking; no stored coordinates.
- App Library: label-initial grouping (A–Z, then "#"). It is not a Play Store category view — Android gives the launcher no reliable per-app category.
- Control Center: rounder cards and a larger header on the same Personal Panel. It opens the same Android settings screens and the same vertical sliders. It does not replace the system shade, the lock screen or the keyguard.

## Home-screen widget pack

Ten real Android home-screen widgets (one shared helper, `WidgetKit`, with one provider, layout and appwidget-provider XML per widget), so they can be placed on the phone's **default launcher** — Vivo Home / OriginOS — without setting this app as the default Home:

- **Add them:** on the default Home screen, long-press an empty area → Widgets → Personal Launcher Mobile → **Personal Weather** → drag it onto the Home screen. The Harmony-style weather card uses a photo sky and a sun or moon orb with weather condition overlays. Compact size shows place, temperature, condition and high/low; widening it reveals feels-like, humidity, wind, rain chance and sunrise/sunset. Other clock/weather widgets are listed below. Every widget can be resized (minimum 110dp).
- **The 10 widgets:**
  1. **Analog Clock** — small 2x2, light face, glass card.
  2. **Analog Clock Dark** — small 2x2, dark navy face with white hands.
  3. **Analog Clock + Weather** — medium 4x2: analog clock on the left, date and live weather on the right.
  4. **Digital Clock + Weather** — medium 4x2: big digits, date and live weather.
  5. **Digital Clock** — small 2x2: big digits and date, no weather.
  6. **Weather** — medium 4x2: big current temperature, condition and today's high/low, no clock.
  7. **Analog Clock + Date** — small 2x2: minimal dial (hour and minute hands only) with the date below.
  8. **Big Clock + Weather** — large 4x4: big analog clock, digital time, date and live weather.
  9. **Mechanical Clock** — small 2x2, white numbered dial in a black tile with an orange second hand. Android draws the hands inside the stock launcher.
  10. **Clock + Weather** — medium 4x2, transparent clock beside a blue panel with location, temperature, condition, high/low and sunrise or sunset. Weather refreshes on the Android widget interval.
- **Clocks:** analog hands are drawn by Android from the system time (white dial with tick marks, dark hour/minute hands, orange second hand — all drawn from scratch in this repo); digital digits use a self-updating TextClock. The hands and digits always show the real time.
- **Weather (detailed, not just a temperature line):** Open-Meteo by default (free, no key), current coarse location once per refresh, Okara (30.81, 73.45) as the labelled fallback ("Okara · fallback"). When the user pastes his own Google Weather API key in Launcher settings ("Google Weather API key", stored on the phone only), the same widgets and screens use Google instead (current + hourly + daily, 3 calls a refresh, mapped into the same data shape); the field empty — or any Google failure — keeps Open-Meteo. Offline it shows the last cached reading; with no reading at all it says "Weather unavailable" — the line is never blank or hidden. What each weather widget shows depends on its size: the Weather widget and the Big Clock + Weather widget show the current temperature, condition, high/low, feels-like, humidity, wind speed + compass direction, rain chance and the sun line; the Big widget also shows pressure and cloud cover. The Analog Clock + Weather and Digital Clock + Weather widgets show the temperature, condition, high/low, feels-like, wind and the sun line in compact 2-column rows. The Clock + Weather widget shows the big temperature, condition, high/low and the sun line on its blue panel. A missing value shows "—", never a blank.
- **Sunrise/sunset line:** every weather widget has a sun line with its own sunrise/sunset icon. Before sunrise it shows today's sunrise ("Sunrise 6:23 AM"); during the day it shows today's sunset ("Sunset 5:20 PM"); after sunset it shows tomorrow's sunrise ("Sunrise tomorrow · 6:23 AM"). Times are 12-hour AM/PM. With no sun data the line says "Sunrise/Sunset —".
- **Location permission:** a widget cannot ask for a runtime permission itself. Tap a weather widget once to open the Weather screen (or a clock widget to open the app), allow location when Android asks (coarse only, asked once), and the widgets show the current location's weather. Deny it and they use the Okara fallback. No fine location, no continuous or background tracking, no stored coordinates. The app refreshes the widgets when it resumes, so granting permission updates them right away.
- **Updates:** Android refreshes weather widgets about every 30 minutes; the Harmony sky, sun/moon and condition artwork is rendered again with each weather reading. Android's remote home-screen widget system does not support the continuous rain/snow animations used by the active TV launcher scene. Clock hands move inside the widget host between refreshes.

Weather artwork credits: Moon — [NASA SVS, Ernie Wright](https://svs.gsfc.nasa.gov/5587/), eight approximate phase samples from 2026 (frames 0060, 0149, 0237, 0326, 0415, 0503, 0592, 0680); Sun — [NASA/SDO AIA 171 Å](https://sdo.gsfc.nasa.gov/assets/img/latest/latest_512_0171.jpg), false-colour image from 20 December 2026; clouds, fog and storm scenes — NOAA/NWS JetStream.

## Home analog clock (smooth sweep)

The launcher Home card shows analog and digital clocks, the date, and weather. Its analog hand sweeps at about 10 frames per second while Home is visible. On the stock launcher, Android draws the analog hands at the rate supported by the device.

To set the TV weather location from the phone, add **Personal Weather** to the default launcher's Home screen and tap it to open the Weather screen. Choose **Use this phone's location on TV**, allow approximate location if asked, then copy the seven-character code. On TV, open **Settings → Weather → Weather city → Use phone code** and enter it. This sends the same rounded phone location to TV through the code; no account or location server is involved.

What they are **not**: these are our own widgets, built from scratch in this repo — they are **not Apple’s official widgets** and they do not copy Apple’s code or assets. They are not a lock screen, they do not replace the system shade, and they do not host other apps’ widgets.

## Weather screen

A full Weather screen (`WeatherActivity`, glass/dark design) opens when you tap a weather widget, or tap the weather line on Home:

- **Now:** big current temperature, condition and its icon (our own drawables), location label ("Current location" or "Okara · fallback") and the date.
- **Details grid:** feels-like, high/low, humidity, wind speed + compass direction, pressure, cloud cover, precipitation, rain chance and UV index. A missing value shows "—".
- **Sunrise & Sunset:** both times, a sun arc showing where the sun is in the day, and the next-event line (sunrise before sunrise, sunset during the day, tomorrow's sunrise after sunset).
- **Hourly:** the next 12 hours — time, condition icon, temperature and rain chance.
- **7-day forecast:** day name, condition icon, rain chance, high/low.
- **Offline:** the last cached data is shown. **Refresh weather** reloads the feed; with no data at all the screen says "Weather unavailable" instead of staying blank.

The Weather screen is our own design, built from scratch in this repo — it is not Apple's official weather app and it copies no Apple code or assets.


## Mobile control-center styling

Icon-only Home toolbar, icon dock, theme-owned glass bevels, compact notification action rows and full-height level capsules replace the initial text-button prototype. Where Android reports cross-window blur support, the panel blurs the app behind it; otherwise it uses a readable solid palette. Android remains responsible for the system shade and protected dialogs. The accessibility handle is an optional alternate entry gesture, not a replacement SystemUI implementation.

## Restoring the initial test preferences

After retaining an explicit XML backup from the debug test installation, use Launcher settings → Import saved settings (.xml). Only whitelisted Home/dock, wallpaper URI, selected style and per-theme appearance values are imported; permissions, notification data and signing material are excluded. The file is size-bounded and parsed before preferences are changed. Android-controlled permissions and persisted photo access must be granted separately after a signature-change reinstall.

The Harmony weather widget uses two 96 × 96 frames in both layouts. The widget host runs the transition when visible. There is no background animation service. Hosts that suppress widget animation can still show the current weather.
