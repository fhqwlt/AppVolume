# Per-App Volume (com.zbright.volume)

**[Download APK](https://github.com/fhqwlt/AppVolume/releases/latest)** · No root required

[简体中文](README.md) | **English**

Remembers a separate **media volume** for each app you care about, and applies it the moment you switch to that app. If you change the volume with the hardware keys inside that app, the new level gets remembered too.

No root. No Xposed.

Package: `AppVolume.apk` (minSdk 26 / targetSdk 34, signed)

---

## 1. Why this has to be switch-based

Android splits volume by **audio stream**, not by app:

| Stream | Who uses it |
|---|---|
| `STREAM_MUSIC` | Music, video, TikTok, Bilibili, podcasts, games — **all share this one** |
| `STREAM_RING` | Incoming ringtone |
| `STREAM_NOTIFICATION` | Notifications |
| `STREAM_ALARM` | Alarms |
| `STREAM_VOICE_CALL` | In-call audio |

So ringtone volume and music volume are already separate streams with their own memory. What is actually missing is a distinction **between TikTok and your music app**, and with no root and no platform signature there is no API that can split that.

The "per-app volume" on Xiaomi and Samsung devices is implemented inside the vendor's own `AudioService`. Third-party apps cannot reach it.

This app therefore **switches gears**: each managed app stores one level, and when it comes to the foreground that level is written to the system, so what you hear changes accordingly. Two consequences: two managed apps playing at once will fight over the same stream (the last one to switch wins), and the volume jumps briefly at the switch.

---

## 2. Install and permissions (two steps, once)

1. Install `AppVolume.apk` and open it.
2. Tap **"Enable: Accessibility service"** → find "Per-App Volume · Memory" in the system list → turn it on.
   - The accessibility service is used purely as a **long-lived host process** here (keeps the app alive in the background). It does not read the screen.
3. Tap **"Enable: Usage access"** → find "Per-App Volume" → turn on "Allow access to usage data".
   - This is what identifies which app is currently in the foreground; it is the signal source for the whole mechanism.
4. Back in the app, tap **"Add apps to manage"** and tick TikTok, WeChat, Bilibili, etc.

Both status lines at the top of the main screen turning green ("On") means setup is done.

After that just use your phone normally. Reboots need no attention.

### If it refuses to install

The APK is self-signed (RSA 2048, valid until 2056) and is not distributed through any app store, so the first install runs into a few OS-level gates. The package itself is fine — here is each gate:

- **"Installing from unknown sources is blocked"** — allow your browser or file manager to install. It won't ask again for the same source.
- **Play Protect says "Unrecognized app"** — tap "Install anyway". It only means Google has not seen this package before; it is not a malware verdict.
- **Xiaomi / Redmi "Pure Mode"** — Settings → Apps → Pure Mode → off, otherwise non-store packages are blocked outright.
- **Huawei / Honor** — you will be pushed toward AppGallery; turn off Pure Mode in Settings → System & updates first.
- **Download won't start inside WeChat / QQ** — that is their in-app browser restriction. Open the Releases page in a system browser.
- **"Package parse error" or signature conflict on update** — a build signed with a different key is already installed under the same package name. Uninstall first. As long as future builds use the same `keystore.jks`, this never happens again.

---

## 3. Everyday use

- Set the volume with the hardware keys inside a managed app → it is written into that app's profile automatically.
- Switch to another managed app → its own stored level is applied.
- Adjust volume on the launcher, in Settings, or in an unmanaged app → nothing is recorded, so you can't pollute a profile by accident.
- The per-app sliders on the main screen edit the stored profile directly. They do not change the current system volume; the change takes effect on the next switch.
- The 🔓 / 🔒 on each row is the **lock** toggle — see the next section.

### Lock (pin one app to a fixed volume)

By default every app is "remember what I left it at". For apps where you want one fixed level every time (Douyin parked at 40, so a random video can't blast you at midnight), tap the small 🔓 on that row — it turns into 🔒:

- **The locked value is the number on that row's slider.** While locked, dragging the slider redefines the fixed value itself.
- **The hardware keys still work inside that app and are not fought.** That adjustment is simply not written into the profile.
- **Next time you open the app, volume snaps back to the locked value**, no matter what it was when you left.
- Tap 🔒 again to go back to "remember last".

A hard lock (pressing volume keys inside the app is instantly pushed back) is deliberately not implemented — the soft lock never fights your fingers.
### Coexisting with the hardware keys (important)

They never fight each other. The rules:

1. **The moment you press a key, the app backs off.** A volume change opens a 1.5 s avoidance window during which nothing is written — you can hold the key for a dozen steps and it won't be overwritten halfway.
2. **Whatever you dial in is immediately attributed to the current app**, recorded within 0.7 s. No "save" step.
3. **If an app switch lands while you are still pressing keys, the switch is deferred** until you stop (1.5 s of no input), then the new app's level is applied. Worst case you wait 1.5 s; your continuous adjustment is never interrupted.
4. **Writes from this app never pop the volume panel** (`setStreamVolume` with flag 0), so the panel you opened doesn't flicker or jump.
5. **Echoes of our own writes are recognized and ignored** (500 ms suppression window), so they are never mistaken for your key presses and don't corrupt the profile.
6. **Volume changes on the launcher, in Settings, or in unmanaged apps are not recorded.**
7. When the system volume panel (part of SystemUI) appears, **the current volume ownership is not cleared**. Early builds got this wrong: the panel appearing dropped ownership, and that adjustment was then attributed to no app at all.

The one thing that cannot be avoided: if you switch apps while the volume panel is open, the number shown there can briefly disagree with the real value. That is Flyme's own panel refresh lag — close and reopen it and it is correct.

---

## 4. Measured on real hardware

Device: MEIZU 20 Pro (`391QYFDK222MY`), Android 16 (API 36), Flyme 12.6.0.0A

| Test | Result |
|---|---|
| Max media volume | 60 on this device (read dynamically via `getStreamMaxVolume`, not hardcoded) |
| TikTok profile 32 / WeChat profile 12, switching back and forth | 32 → 12 → 32 → 12, all exact |
| Press keys in TikTok 48→32, go home, re-enter TikTok | Back to 32 automatically (recording works) |
| Set volume to 40 on the launcher, then enter TikTok | Still 32 (launcher changes are not recorded) |
| Press volume-up 3× in TikTok (32→44) | No interference, 44 recorded immediately |
| Switch to WeChat 0.6 s after pressing a key | Stays at 44 (avoidance window held, no forced write) |
| Same case, 3.6 s after switching | Becomes WeChat's 12 (deferred switch applied after you stop) |
| Set 20 in WeChat, switch to TikTok and back | TikTok 44 / WeChat 20, each preserved |
| After reboot, enter TikTok / WeChat directly | 32 / 12 automatically, without opening this app |

---

## 5. Pitfalls (why the code looks like this)

1. **Accessibility events are not dispatched on Flyme.**
   After enabling via `settings put secure enabled_accessibility_services`, the service does bind and `onServiceConnected` does run, but `onAccessibilityEvent` never fires — not once. So foreground detection cannot rely on watching window changes.

2. **`AudioPlaybackCallback` cannot see what other apps are playing.**
   What a third-party app receives from `getActivePlaybackConfigurations()` is **sanitized**: `getClientUid()` and `getAudioAttributes()` are stripped, so the package name can never be matched. "Detect who is making sound" is closed to ordinary apps.

3. **Meizu doesn't store volume in the standard key.**
   Flyme uses device-suffixed keys such as `volume_music_speaker` and `last_volume_music_speaker`; the standard `Settings.System.volume_music` is out of sync (it sat at a stale value the whole time). Watching the settings database therefore misses changes — reading `AudioManager.getStreamVolume()` every 700 ms and comparing is reliable.

4. **Pressing a key pops the system volume panel**, which produces a SystemUI window event. Early builds cleared the "current profile" here, so the volume change that followed was attributed to no app. Those events are now ignored without clearing state.

5. **`GET_USAGE_STATS` cannot be granted over adb.** Meizu blocks `appops set ... GET_USAGE_STATS allow` (it returns `default`), so it must be toggled by hand in Settings. Also, the APK must declare `PACKAGE_USAGE_STATS`, otherwise the app never appears in that list at all.

---

## 6. Known limitations

- When two managed apps play audio at the same time, only the one switched to last has its own level.
- Foreground detection lags about 0.7 s, so the old level may sound for a moment at the switch.
- Volume is only recorded while a managed app is in the foreground. Adjusting on the launcher is deliberately not recorded — otherwise launcher volume would leak into some app's profile.
- Sliders on the main screen edit profiles; they do not change the audio currently playing.
- Add the app to the battery whitelist (Flyme: Settings → Battery → Background app management → allow background running) so it isn't reclaimed during long idle periods. The accessibility service itself is rarely killed.

---

## 7. Build

Fully offline, no Gradle and no Maven:

```
AppVolume\
  build.ps1            manual aapt2 → javac → d8 → zipalign → apksigner
  fetch-toolchain.ps1  downloads JDK17 + build-tools 34 + platform 34 (~300MB)
  keystore.jks         local signing key (not committed; generate your own with keytool)
  AndroidManifest.xml
  src\com\zbright\volume\{VolumeService,VolumeStore,MainActivity,AppPickerActivity,AppEntry}.java
  res\...
```

Rebuild:

```
pwsh -NoProfile -File .\build.ps1
adb install -r AppVolume.apk
```

Updating an installed copy requires the same `keystore.jks`; a different key makes the system reject the install (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

---

## Support

If it's useful to you, feel free to buy me a coffee. Any amount, scan the code:

<p align="center">
  <img src="assets/reward/wechat.png" width="240" alt="WeChat Pay QR">
</p>
