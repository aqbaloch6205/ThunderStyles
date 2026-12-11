# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization.

**Home (v2):** OEM-style hub. A big Wallpapers hero card (fanned poster preview) and a 2-column grid of "Soon" cards:
Lock screen, Always-on display, Fingerprint, Notification sounds, Ringtones, Clock, Icons, Glass, Fonts, Accent colour,
Themes, Haptics, Animations. Icons are drawn in code (`Glyph` in `UiKit.kt`), so a new card is one line in `HomeActivity.items`.
Only Wallpapers is live for now.

## Wallpapers
Reads the ROM folder (scanned, nothing hard-coded per file):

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
