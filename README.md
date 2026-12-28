# Audio Boost

A tiny open source Android app that amplifies your phone's audio beyond the normal maximum volume.

- Gain from 0 to +20 dB, with a slider and quick presets
- Keeps working in the background, with ±2 dB and off buttons in the notification
- Media volume slider in the same screen
- No ads, no trackers, no Internet permission
- About 25 KB, no third-party libraries

<p>
  <img src="docs/screenshots/off.png" width="30%" alt="Boost off, set to +5 dB">
  <img src="docs/screenshots/on.png" width="30%" alt="Boost on at +10 dB">
  <img src="docs/screenshots/warn.png" width="30%" alt="Boost on at +15 dB, with the hearing and speaker warning">
</p>
<p>
  <img src="docs/screenshots/notification.png" width="60%" alt="Notification with the −2 dB, +2 dB and off buttons">
</p>

The screenshots show the Italian interface.

## Install

Download `AudioBoost.apk` from the [latest release](https://github.com/WilliamFalci/audio-boost/releases/latest), open it on your phone and allow installing from unknown sources.

Requires Android 8.0 or later. The interface is in English and Italian and follows the phone language. On Android 13 or later you can also choose it in the app's system settings.

> [!WARNING]
> Above +10 dB the sound may distort and, over time, damage your hearing and your speaker. Start low, especially with headphones.

## Boost methods

Whether a method works depends on the phone maker and Android version. If you hear no difference, try another one.

| Method in the app | How it works | Applies to |
|---|---|---|
| Standard | `LoudnessEnhancer` on the global audio session | All audio |
| Alternative | `DynamicsProcessing` with a limiter on the global audio session (Android 9+) | All audio |
| Per app | `LoudnessEnhancer` on the sessions that apps announce | Compatible apps only, mostly music players |

Android has deprecated effects on the global session, so some phones may ignore them. Phone calls are usually not amplified. With "Per app", stop and restart playback after turning the boost on.

## Permissions

| Permission | Why |
|---|---|
| `MODIFY_AUDIO_SETTINGS` | Apply the audio effect |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the boost on in the background |
| `POST_NOTIFICATIONS` | Show the notification with the controls |

## Build

You need a JDK (17 or later) and the Android SDK with platform 36 and build-tools 36.1.0. Gradle is not used.

```bash
ANDROID_HOME=/path/to/sdk JAVA_HOME=/path/to/jdk ./build.sh
```

The signed APK is written to `dist/AudioBoost.apk`. The first build creates your own signing key in `~/.audioboost-android`: back it up, because updates must be signed with the same key.

## License

[MIT](LICENSE)
