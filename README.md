# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization. Step 1: **Wallpapers**. The "Styles" tab lists what comes next
(Glass, Icons, Clock, Accent, Fonts), greyed out for now.

## Wallpapers
Reads the ROM folders (scanned, nothing hard-coded per file):

```
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Light.webp
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Dark.webp
/product/media/ThunderWallpapers/Preview/<Category>.jpg      (ignored by the app)
```

- Grid with category chips and a Light / Dark switch; tap a design for a full-screen preview (tap the picture to hide the panel).
- Set as **Home**, **Lock** or **Both** (`SET_WALLPAPER`, a normal permission).
- **Auto light / dark**: one design, its Light picture by day, its Dark picture when the system theme goes dark. The app is
  `android:persistent`, so on the ROM (`/system_ext/priv-app`) it reacts the moment the theme flips. A plain adb install
  only reacts while the process is alive.
- Answers `android.intent.action.SET_WALLPAPER`, so the launcher / Settings can open it as the wallpaper picker.

## Build
GitHub -> Actions -> "Build Thunder Styles APK" -> artifact `ThunderStyles-apk`
(`ThunderStyles-debugsigned.apk`; also `ThunderStyles.apk` platform-signed if the repo has the same secrets as ThunderSmartPage:
`PLATFORM_PK8_B64`, `PLATFORM_X509_B64`).

## Quick test (no flashing)
```
adb install -r ThunderStyles-debugsigned.apk
adb push ThunderWallpapers /sdcard/Android/media/com.thunder.styles/
```

## ROM install
```
/system_ext/priv-app/ThunderStyles/ThunderStyles.apk      (platform key)
/product/media/ThunderWallpapers/...                       (the wallpapers)
```
No privapp-permissions xml is needed (only normal permissions).

## Logs
`adb logcat -s ThunderStyles`
