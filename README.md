# SoftBuzz（通知短震）

An Android app that replaces each app's notification vibration with a style you pick, such
as one light tick in place of a long "bzzz, bz-bz". Android has no per-app vibration
setting, and on Pixel phones there is no way to change a channel's pattern without root.

把各 App 的通知震動換成你選的樣式，例如把一長串「吱～吱吱」換成輕輕一下。介面是繁體中文。

- One style per app, the same in ring and vibrate mode: unchanged, none, faint tick, light
  tick, clear tick, or two light ticks.
- Calls and alarms are never touched.
- Two permissions, both local: `VIBRATE`, and `POST_NOTIFICATIONS` for the built-in test
  button. **No `INTERNET` permission.** It reads which app posted and how the notification
  would alert, never the content. It stores only package names, the style you picked and when
  each app last notified.

## Requirements

- Android 16 (API 36) or later. The hold relies on `VibrationEffect.createRepeatingEffect`.
- Tested on a Pixel 9 Pro and a Pixel 11 Pro XL only. The trick depends on how the system
  arbitrates vibrations, which is not documented and may differ on other manufacturers'
  phones or in later Android versions.

## How it works

You cannot cancel or rewrite another app's vibration. The app relies on three observed
behaviors that are not in Android's documentation:

1. **The sound-to-vibration buzz arrives late.** In vibrate mode, Android turns a
   notification's sound into a vibration, using the channel's own pattern. It starts about
   0.45 to 0.7 s after the notification is posted. `dumpsys vibrator_manager` shows it with
   "(Delayed)" in the reason. In ring mode, channels with vibration on behave the same way.
2. **An ongoing repeating vibration wins.** When the listener sees a notification from an app
   with a style, it immediately plays the style followed by a silent repeat
   (`createRepeatingEffect(tick, 1 s silence)`, `USAGE_NOTIFICATION`), then cancels it after
   1.5 s. At the same importance the ongoing repeating vibration takes precedence, so the
   app's delayed buzz is dropped and logged as `ignored_for_ongoing`. A new hold replaces an
   old one, which covers a second app arriving mid-hold. An app left unchanged that arrives
   during a hold gets a "clear tick" in place of its own buzz, which the hold blocked.
3. **Do Not Disturb hides the real ringer mode.** With DND on, `AudioManager` reports silent
   to apps, yet notifications DND allows still vibrate per the internal ringer mode. The app
   reads `Settings.Global` `mode_ringer` instead.

### Known limitations

- Keyboard haptics are also blocked during the 1.5 s hold.
- A channel that vibrates without sound buzzes immediately. The tick can only cut it short.
- If an unchanged app posts and a styled app ticks right after, the unchanged app's own
  buzz is swallowed.
- Work profile notifications are invisible if the employer restricts which notification
  listeners may see them, which device policy controllers commonly do.

## Build and install

Gradle 9 needs JDK 17 or later to run. The project toolchain is JDK 21, which Gradle
downloads on its own.

```sh
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Open the app and tap 通知存取權設定 to grant notification access, or use adb:

```sh
adb shell cmd notification allow_listener com.qtds35k.softbuzz/com.qtds35k.softbuzz.TickService
```

### Testing

Post a test notification built like a messaging app's channel (sound on, vibration off):

```sh
adb shell am start --activity-single-top -n com.qtds35k.softbuzz/.MainActivity --ez simulate true
```

Add `--ez buzzing true` for a channel with vibration on. Then check
`adb shell dumpsys vibrator_manager` (the app's own vibration should read
`ignored_for_ongoing`) and `adb logcat -s SoftBuzz`.

## License

MIT
