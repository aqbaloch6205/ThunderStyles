# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization.

**Home (v3, ColorOS-style):** big Styles title, a calm Wallpapers hero card (three posters), then grouped list cards
(Display / Sound and feel / Look) with flat coloured icon squircles and a "Soon" tag on every row. Icons are drawn in code
(`Glyph` in `UiKit.kt`); a new row is one line in `HomeActivity.groups`. Only Wallpapers is live for now.

**Launcher icon:** two wallpaper cards (tilted back, white front with sun and hills) on a Thunder blue-violet gradient,
with a themed (monochrome) version.

## Wallpapers
Reads the ROM folder (scanned, nothing hard-coded per file):

```
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Light.webp
/product/media/ThunderWallpapers/<Category>/<Name>/Thunder_<Name>_Dark.webp
/product/media/ThunderWallpapers/Preview/<Category>.jpg      (ignored by the app)
```

- One section per category (Signature, Aviation, ...), posters scroll sideways; Light / Dark switch in the top bar; tap a design for a full-screen preview (tap the picture to hide the panel).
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
