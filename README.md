# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization.

**Home:** big Styles title, a Wallpapers hero card (three fanned posters) and a 2-column grid of "Soon" cards (Lock screen,
Always-on display, Fingerprint, Notification sounds, Ringtones, Clock, Icons, Glass, Fonts, Accent colour, Themes, Haptics,
Animations, Status bar). Icons are drawn in code (`Glyph` in `UiKit.kt`); a new card is one line in `HomeActivity.items`.
Only Wallpapers is live for now. The look follows the OEM (ColorOS-style) geometry: 28-32 dp corners, pill controls, one set of motion curves (`Motion` in `Look.kt`).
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
- **Floating switch** at the bottom: **Wallpapers** | **Live**. Live shows the installed live wallpapers (poster + LIVE badge);
  the Light / Dark switch is hidden there. Tap one -> the system's own live preview opens with its Set button; when you come
  back and it really is set, it goes into Recent (and Auto light / dark is turned off).
- Answers `android.intent.action.SET_WALLPAPER`, so the launcher / Settings can open it as the wallpaper picker.

## Unlock style
Second live page (`UnlockActivity`): lock screen effects (Off, Water, Aura, Aurora, Prism, Bloom, Edge, Halo, Glint, Veil, Thunder,
Stardust, Sonar, Random), "Home after unlock" (Off, Zoom, Rise, Soft, Spring, Ripple, Float, Drop, Sweep, Burst, Twist, Random) and a
**Duration** card with two sliders (lock screen effect 0.5-3 s, home settle 0.3-2 s). New styles carry a Premium / Unique badge.
`UnlockKit.kt` is a copy of the engine's `UnlockStyle.kt` / `UnlockSettle.kt` (ids, AGSL, maths): keep both in sync.
Settings.System keys: `thunder_glass_unlock_style`, `thunder_glass_unlock_settle`, `thunder_glass_unlock_ripple_duration`, `thunder_glass_unlock_settle_duration`.

## Live wallpapers (where to put them)
A live wallpaper is its **own APK** (a `WallpaperService`, e.g. `ThunderLiveSunset`). Styles finds it by itself: nothing to register,
no folder of pictures. Rules:

1. The **package name must start with `com.thunder.live.`** (e.g. `com.thunder.live.sunset`). Others are ignored.
2. In its `res/xml/wallpaper.xml` set `android:thumbnail` (the poster, 1080:2460 looks best), plus `android:author` / `android:description`.
   The service `android:label` is the name shown under the poster.
3. Put the APK on the ROM (normal app, no privileges needed):

```
/product/app/ThunderLiveSunset/ThunderLiveSunset.apk       (one folder per live wallpaper)
/product/app/ThunderLive<Name>/ThunderLive<Name>.apk       (next ones)
```
   (platform-signed in `/system_ext/priv-app/` also works, but is not needed).
4. Quick test without flashing: `adb install -r ThunderLiveSunset-debugsigned.apk`, then open Wallpapers -> **Live**.

Styles needs `<queries>` for `android.service.wallpaper.WallpaperService` (already in its manifest) to see them. Setting goes through
the system's live wallpaper preview (`ACTION_CHANGE_LIVE_WALLPAPER`), so no extra permission is needed.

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
No privapp-permissions xml is needed (only normal permissions).

## Logs
`adb logcat -s ThunderStyles`
