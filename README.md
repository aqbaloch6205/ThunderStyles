# Thunder Wallpapers & Styles

`com.thunder.styles` — the Thunder OS hub for customization.

**Home:** big Styles title, a Wallpapers hero card (three fanned posters) and a 2-column grid of "Soon" cards (Lock screen,
Always-on display, Fingerprint, Notification sounds, Ringtones, Clock, Icons, Glass, Fonts, Accent colour, Themes, Haptics,
Animations, Status bar). Icons are drawn in code (`Glyph` in `UiKit.kt`); a new card is one line in `HomeActivity.items`.
Only Wallpapers is live for now. The preview screen (and its back button) is frosted glass (`GlassBox`).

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
