# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization.

**Home:** big Styles title, a Wallpapers hero card (three fanned posters) and a 2-column grid of "Soon" cards (Lock screen,
Always-on display, Fingerprint, Notification sounds, Ringtones, Clock, Icons, Glass, Fonts, Accent colour, Themes, Haptics,
Animations, Status bar). Icons are drawn in code (`Glyph` in `UiKit.kt`); a new card is one line in `HomeActivity.items`.
Live now: Wallpapers, Unlock style, Always-on display and Lock screen. The look follows the OEM (ColorOS-style) geometry: 28-32 dp corners, pill controls, one set of motion curves (`Motion` in `Look.kt`).
List sections and cards are frosted over a soft `Aurora` backdrop (`FrostDrawable`); the preview panel is live frosted glass (`GlassBox`).

**System app, no app-drawer icon:** `HomeActivity` has no LAUNCHER category. The engine's home edit bar ("Wallpaper & style")
opens it. Manual: `adb shell am start -n com.thunder.styles/.HomeActivity`.

**Launcher icon:** two wallpaper cards (tilted back, white front with sun and hills) on a Thunder blue-violet gradient,
with a themed (monochrome) version.

## Wallpapers
Reads the ROM folder (scanned, nothing hard-coded per file):

```
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Light.webp
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Dark.webp
/product/media/ThunderWallpapers/Preview/<Category>.jpg      (ignored by the app)
```

- One frosted section per category (Signature, Aviation, ...), posters scroll sideways; Light / Dark switch in the top bar; tap a design for a full-screen preview (tap the picture to hide the panel).
- **Preview:** swipe left / right anywhere to move to the next / previous design (the new picture slides over the old one, with a rubber band at the ends). Pick **Home screen**, **Lock screen** or **Both**, then tap **Apply**: the button shrinks to a spinner, turns green with a tick and grows back with "Applied" (nothing is applied by merely tapping a target). `SET_WALLPAPER` is a normal permission.
- **Readable glass:** the panel and the back button measure the brightness of the picture behind them (`Luma`) and switch between light glass (dark text) and dark glass (white text); the tone blends while swiping. Status / navigation bar icons follow the picture too.
- **Transitions:** Home -> Wallpapers slides with parallax, Wallpapers -> Preview zooms (`res/anim/oem_*`, set with `overrideActivityTransition`).
- **Auto light / dark**: one design, its Light picture by day, its Dark picture when the system theme goes dark. The app is
  `android:persistent`, so on the ROM (`/system_ext/priv-app`) it reacts the moment the theme flips. A plain adb install
  only reacts while the process is alive.
- **Recent** is the first card: a **Gallery** card (tap -> system photo picker) followed by the last 5 wallpapers the user really set
  (ROM designs, gallery photos and live ones). Nothing is added by merely opening a preview, only a successful Apply / Set.
- **Gallery photo:** the picked photo is copied into the app (`files/gallery/`, EXIF rotation applied, huge photos scaled to 4096 px)
  and opens in the **same preview** as the ROM wallpapers (Home / Lock / Both + Apply). A photo has one picture, so Light / Dark
  and Auto light / dark are hidden for it. Photos that fall out of Recent are deleted. Setting a photo turns Auto light / dark off.
- **Floating switch** at the bottom: **Wallpapers** | **Live**. Live is a list of wide cards (not poster rows): full-bleed
  picture, pulsing LIVE badge, name, play button. The Light / Dark switch is hidden there.
- **Own live preview + apply** (`LivePreviewActivity`, no system screen): the live scene plays full screen inside Styles
  (embedded with `SurfaceControlViewHost` from the live APK's `PreviewService`), a switch picks the state to look at
  (**Home / Lock / AOD**), then **Home screen / Lock screen / Both** + **Apply** (same pill button as the still wallpapers).
  If the live picture cannot start, the poster is shown instead.
- **How Apply sets it** (`LiveApply`): with the platform key it calls the system's `setWallpaperComponentWithFlags` (permission
  `SET_WALLPAPER_COMPONENT`) and sets Home / Lock / Both directly. On a debug / test install that permission is missing, so it
  hands over to the system's own Set dialog and records the result when you come back. Either way it goes into Recent
  and turns Auto light / dark off.
- Answers `android.intent.action.SET_WALLPAPER`, so the launcher / Settings can open it as the wallpaper picker.

## Unlock style
Second live page (`UnlockActivity`): lock screen effects (Off, Water, Aura, Aurora, Prism, Bloom, Edge, Halo, Glint, Veil, Thunder,
Stardust, Sonar, Random), "Home after unlock" (Off, Zoom, Rise, Soft, Spring, Ripple, Float, Drop, Sweep, Burst, Twist, Random) and a
**Duration** card with two sliders (lock screen effect 0.5-3 s, home settle 0.3-2 s). New styles carry a Premium / Unique badge.
`UnlockKit.kt` is a copy of the engine's `UnlockStyle.kt` / `UnlockSettle.kt` (ids, AGSL, maths): keep both in sync.
Settings.System keys: `thunder_glass_unlock_style`, `thunder_glass_unlock_settle`, `thunder_glass_unlock_ripple_duration`, `thunder_glass_unlock_settle_duration`.

## Always-on display
Third live page (`AodActivity`, card "Always-on display" on Home). Top to bottom: master switch, live preview (a black AOD
screen that follows every choice), **Clock style** (System = stock clock untouched, Classic, Stacked, Thin, Outline, Mono, Analog, Thunder, Words), **Clock colour**
(White, Ice, Violet, Amber, Mint, Rose, Thunder gradient), **Show on screen** (date, notification icons, battery),
**Live wallpaper on AOD** (Normal / Full screen, the existing `thunder_live_aod_mode`) and a **Schedule** (from / until).
`AodClockPainter.kt` (ids + the drawing of every clock; **identical copy lives in ThunderGlassEngine**, only the package line differs, keep both in sync), `AodKit.kt` (keys, preview `AodScreen`, schedule keeper `AodSchedule`).

| Key | Where | Meaning |
|---|---|---|
| `doze_always_on` | Settings.**Secure** | master switch (the system's own key, so Settings stays in sync) |
| `thunder_aod_clock_style` | System | 0 System (stock), 1 Classic, 2 Stacked, 3 Thin, 4 Outline, 5 Mono, 6 Analog, 7 Thunder, 8 Words |
| `thunder_aod_clock_color` | System | 0 White, 1 Ice, 2 Violet, 3 Amber, 4 Mint, 5 Rose, 6 Thunder gradient (ice `#BFE3FF` to violet `#C7B8FF`) |
| `thunder_aod_show_date` / `_show_notifications` / `_show_battery` | System | 0 / 1, default 1 |
| `thunder_aod_schedule`, `_schedule_start`, `_schedule_end` | System | 0 / 1, minutes after midnight (default 22:00 to 07:00) |
| `thunder_live_aod_mode` | System | 0 Normal, 1 Full screen (live wallpapers, see above) |

- **Schedule works inside Styles**: the app is persistent, so it listens to the minute tick and writes `doze_always_on` when
  the wanted state changes (start / end time). A manual switch in between stays until the next time. No alarm permission needed.
- **Needs `WRITE_SECURE_SETTINGS`** (master switch + schedule): platform key + the line in `privapp-permissions-thunderstyles.xml`
  (updated in this version, copy it again with the APK). Test install: `adb shell pm grant com.thunder.styles android.permission.WRITE_SECURE_SETTINGS`.
- **The real AOD clock** is drawn by ThunderGlassEngine (`AodOverlay`, see its README): style 0 touches nothing, 1-8 replace the stock
  clock while the always-on display is showing. Needs the engine dex from the same version.
- **Not wired on the ROM yet:** the three "Show on screen" switches (date, notification icons, battery) are saved but nothing reads them yet.

## Live wallpapers (where to put them)
A live wallpaper is its **own APK** (a `WallpaperService`, e.g. `ThunderLiveSunset`). Styles finds it by itself: nothing to register,
no folder of pictures. Rules:

1. The **package name must start with `com.thunder.live.`** (e.g. `com.thunder.live.sunset`). Others are ignored.
2. In its `res/xml/wallpaper.xml` set `android:thumbnail` (the picture on the card, a 1080:2460 poster is fine),
   plus `android:author` / `android:description` (shown under the name). The service `android:label` is the name.
3. **No launcher icon:** the APK must not have a `LAUNCHER` activity, so it never shows on the home screen / app drawer
   (ThunderLiveSunset's `DemoActivity` has none; start it with `adb shell am start -n com.thunder.live.sunset/.DemoActivity`).
4. For the in-app live preview add the small `PreviewService` (action `com.thunder.live.PREVIEW`, exported). Copy
   `PreviewService.kt` from ThunderLiveSunset and only change what `onDraw` draws. Messages: ATTACH (token, w, h, display),
   STATE (0 Home, 1 Lock, 2 AOD), DETACH; it answers PACKAGE with the `SurfacePackage`. Without it Styles shows the poster.
5. Put the APK on the ROM (normal app, no privileges needed):

```
/product/app/ThunderLiveSunset/ThunderLiveSunset.apk       (one folder per live wallpaper)
/product/app/ThunderLive<Name>/ThunderLive<Name>.apk       (next ones)
```
6. Quick test without flashing: `adb install -r ThunderLiveSunset-debugsigned.apk`, then Wallpapers -> **Live**.

### Home, Lock and AOD are separate (two kinds of AOD)
A live wallpaper has **three surfaces: Home, Lock, AOD**, and AOD comes in **two kinds** like on OEM phones:

| | Normal AOD (default) | Full-screen AOD |
|---|---|---|
| Look | black screen, thin outlines, a small object low / to the side | the whole artwork, dimmed to ~40 % |
| Space | the top third is empty for the clock (and later widgets) | the clock sits on top of the sky |

- Styles -> Live -> preview: state switch **Home / Lock / AOD**, and **AOD style: Normal / Full screen**. A preview clock shows where
  the clock sits (preview aid only, the real clock is the ROM's). Apply saves the kind to `Settings.System` **`thunder_live_aod_mode`**
  (0 Normal, 1 Full screen; needs WRITE_SETTINGS: platform key has it, a debug install asks once).
- The live wallpaper reads that key every time the screen goes to AOD and watches it with a ContentObserver, so switching it in Styles
  changes the AOD at once.
- For the ROM flow (smali patches later): engine hook `onCommand("com.thunder.live.STATE", x, y, ...)`, x = 0 Home / 1 Lock / 2 AOD,
  y = AOD kind (0 Normal, 1 Full screen; **send -1 to use `thunder_live_aod_mode`**). The preview service takes `STATE` (arg1) and `AOD_MODE` (arg1).
- ThunderLiveSunset: Normal AOD has no sun, no contrail, outlines only, the jet small at the lower right; Full AOD keeps the dimmed
  sky, a faint sun and the jet in mid sky.

### ROM: privapp permission (important)
Direct apply needs `android.permission.SET_WALLPAPER_COMPONENT` (signature|privileged). Because ThunderStyles is in
`/system_ext/priv-app`, copy `rom/privapp-permissions-thunderstyles.xml` to
`/system_ext/etc/permissions/privapp-permissions-thunderstyles.xml` **in the same build**. Without that file a ROM with
privapp enforcement refuses the app (can bootloop). No platform key / test install: nothing to do, the system dialog is used.

Styles needs the `<queries>` for `android.service.wallpaper.WallpaperService` and `com.thunder.live.PREVIEW` (already in its manifest).

## Build
GitHub -> Actions -> "Build Thunder Styles APK" -> artifact `ThunderStyles-apk`
(`ThunderStyles-debugsigned.apk`; also `ThunderStyles.apk` platform-signed if the repo has the same secrets as ThunderSmartPage:
`PLATFORM_PK8_B64`, `PLATFORM_X509_B64`).

## Quick test (no flashing)
```
adb install -r ThunderStyles-debugsigned.apk
adb push ThunderWallpapers /sdcard/Android/media/com.thunder.styles/
adb install -r ThunderLiveSunset-debugsigned.apk      # optional: shows up on the Live page
```

## ROM install
```
/system_ext/priv-app/ThunderStyles/ThunderStyles.apk      (platform key)
/product/media/ThunderWallpapers/...                       (the wallpapers)
```
privapp-permissions xml: see "ROM: privapp permission" above (needed for live apply).

## Logs
`adb logcat -s ThunderStyles`

## Lock screen
The preview and category chips stay fixed at the top; faces (3 per row) and behaviour settings scroll below.
Page `LockscreenActivity`: master switch ("Thunder lock screen"), a live preview (Large clock / Small clock / Always-on),
behaviour switches (burn-in protection, dynamic clock, instant reveal) and a gallery of the 86 clock faces
(`assets/clock_faces/*.json`, grouped by category, drawn by the engine's own `ClockFaceView`). A tap on a face saves it.

How it reaches the lock screen (engine = `ThunderLockEngine` dex in framework.jar, hooks in SystemUI):
- Settings live in `LockPrefs` (SharedPreferences mirror `xmorph_remote`) and are served by `LockPrefsProvider`
  (`content://com.thunder.styles.lockprefs`, protected by `STATUS_BAR_SERVICE`, so only SystemUI can read it).
  Every write notifies `.../changed`, SystemUI re-reads the changed key and the lock screen follows live.
- The engine and the face model are the same sources as the dex (`com.thunder.lock.engine / domain / data`), copied in;
  keep them in sync with ThunderLockEngine when it changes.
- Phrases for data tiles (`data_*`, `fuzzy_*`, `words_*` in `strings.xml`) are read by SystemUI by name.
- Bundled fonts are read from the ROM folder `/system/product/fonts/ThunderClock`, not from the APK.
- Keys written (all in `PrefKeys`): `clock_enabled`, `face_style` (2000 + index of the face), `face_json` (cleared when a
  preset is picked), `burn_in_protection`, `dynamic_clock`, `instant_reveal`.

### Saved screens and the editor (v6.20)
- A **screen** = a Lock side and a Home side that share **one wallpaper** (`editor_screens`: face, colour, size, wall). Picking a
  wallpaper in the editor sets both Home and Lock (`WallApply`, one request at a time, only the latest runs). A screen that had
  no picture gets a copy of the phone's current Lock wallpaper the first time the page opens, so every card owns its picture.
- The editor's **Lock | Home** switch is in the top bar: Lock shows the clock, Home shows the wallpaper with an icon grid
  (`HomeMock`); on Home only the Wall panel is available. Wall = "+ Gallery", the screen's current picture, ROM designs.
- **Opens smooth:** `Pics` keeps decoded wallpapers in memory (`HomeActivity` warms it), so the screens page and the editor draw
  the saved wallpaper on the first frame. The screens window is black (`Theme.Styles.Screens`), so the phone's current wallpaper never
  shows first. Slow work is off the UI thread; only the active card builds its clock before the page appears, the rest fill in when idle.
- **Motion:** spring settle (`Motion.spring`, `Motion.bounce`), rubber band past the first / last card (`rubber()`), velocity based
  swipes, haptic ticks, card <-> editor hand-over without a blink (`Handover`).
- Pictures no screen uses any more (cancelled picks, deleted screens) are removed from `files/screens/` (`Pics.prune`).

Edit tab (element editor) and Weather settings: see below. Not built yet: app-widget picker, depth effect.

## Lock screen data feed (weather, calendar, steps) — `com.thunder.styles.feed`
The clock engine reads `weather_json`, `calendar_json` and `steps_today` from the mirror (`LockPrefs`). The app now writes them,
with no WorkManager / coroutines / Health Connect (Styles has only core-ktx):

| File | Job |
|---|---|
| `WeatherFeed` | settings + status (private prefs `feed_weather`), `refresh()` = location, Open-Meteo / OpenWeatherMap, MET Norway fallback, writes `weather_json` |
| `OpenMeteoSource`, `MetNorwaySource`, `OpenWeatherMapSource`, `CityLookup`, `LocationSource`, `HttpJson`, `WeatherCodes` | ported from XMorphClock, blocking (background thread), English condition names |
| `CalendarFeed` | next events (7 days) -> `calendar_json` |
| `StepsFeed` | step counter sensor, per-day base -> `steps_today` |
| `FeedScheduler` + `FeedJobService` | JobScheduler: weather every N hours (network), calendar on `CalendarContract` change, steps every 15 min; `start()` is called from `StylesApp.onCreate` |
| `FontStore`, `ImageStore` | imported fonts / pictures are written straight into the engine's shared folder (`font_<id>.ttf`, `img_<id>.webp`), served by `LockPrefsProvider` |

Permissions: `INTERNET`, `ACCESS_COARSE_LOCATION`, `READ_CALENDAR`, `ACTIVITY_RECOGNITION`. On the ROM copy
`rom/default-permissions-thunderstyles.xml` to `/system_ext/etc/default-permissions/`. Test install:
`adb shell pm grant com.thunder.styles android.permission.READ_CALENDAR` (same for the other two).

## Editor logic (ported from XMorphClock, package `com.thunder.lock`)
`domain/editor`: `ElementFactory`, `FaceBuilder`, `ItemPlacer`, `ItemSnapper`, `FaceFontRefs`, `FaceImageRefs`, `Match`.
`domain/model`: `ElementKind`, `ItemBounds`, `SnapResult`, `FaceGrid`, `ClockGeometry`, `Weather*`, `CityMatch`.
`data/mapper/CompositionJsonMapper`. These are app-only (not in the engine dex). "My faces" is intentionally not ported:
Screens (`LockScreensActivity`) replace it.

> Not compiled here (no Kotlin toolchain in the sandbox): first CI run will show any errors.


## Editor: the Edit tab (`com.thunder.styles.edit`, Views only)
The lock editor has a fifth tab, **Edit**, next to Style / Colour / Size / Wall. Everything goes through the engine's composition
system (`FaceComposer`, `Composition`), the same as XMorphClock:

- **Select / move:** tap an element on the face (the engine's `layerRects()` is the hit test), drag it; it snaps to the other elements and the
  edges / centre (`ItemSnapper`, pink guides). Tap empty space to deselect. Large / Small / Always-on tabs choose which state is edited.
- **Add:** `+ Add` opens every element kind (clock parts, text, icon, image, card, weather, battery, steps, media, lyrics, calendar, Bluetooth...).
  `ElementFactory` -> `CustomFaces.element` -> `Composition.add`; `ItemPlacer` puts it in a free spot. Image uses the photo picker (`ImageStore`).
- **Selected element:** colour, effect (solid / blend / glass / overlap), align, scale, rotation, opacity, weight, font (bundled + imported `FontStore`), edit text,
  front / back (`Composition.move`), delete, group / ungroup (`ItemGrouping`).
- **Undo / Redo / Reset** (`EditSession`, 60 steps). **Weather** chip opens the weather settings.
- While a face has custom edits the style is locked (swipe / strip ask first), Colour / Size tabs apply to the whole face.
- **Saved in the screen:** `Screen.custom` (`editor_screens[i].custom`) holds the composed face + its parts (`CustomScreen`); `writeScreen(..., custom)`
  writes the composed face to `face_json` (that is what the lock screen draws) and keeps the parts in `editor_custom` so the editor re-opens it.
  A screen with no edits behaves exactly as before.
- Preview data (`EditorData`): the real weather / calendar / steps from the feed, sample values for the rest (media, battery, Bluetooth...).
- Not included: app-widget picker (needs the system widget host), gauge source / tile / Bluetooth slot pickers, depth effect.

## Weather settings (`WeatherSettingsActivity`)
Home card **Weather** (also the Weather chip in the editor): service (Open-Meteo / OpenWeatherMap + key), units, location (this phone or a searched city),
update interval (1 / 3 / 6 / 12 h), permission buttons (location, calendar, steps), status and **Refresh now**. Saved at once through `WeatherFeed.save`.

> Not compiled here (no Android SDK in the sandbox). Syntax was checked with the Kotlin compiler only; the first CI run shows real errors.
