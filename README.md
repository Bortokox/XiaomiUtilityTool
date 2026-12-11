# Xiaomi Utility Tool

An Android app that uses **Shizuku** to debloat **Chinese (CN) MIUI / HyperOS** ROMs on Xiaomi, Redmi and POCO phones. You don't need root or a PC.

## Features
- **Bloatware tab**: a curated list of about 100 CN-ROM packages (ads and analytics, preinstalled Taobao/Douyin/Baidu…, Xiaomi apps, Chinese keyboards, gaming services). Each one is rated **Recommended / Advanced / Expert / Unsafe**. The tab only lists packages that are actually installed.
- **All apps tab**: remove or disable any other app, with a search box.
- **Removed tab**: restore anything you removed or disabled.
- **Whitelist tab**: pick apps and turn on **battery optimization whitelist**, **Autostart** and **No battery restrictions** and **Lock in Recents** in one go (or revert). Each app shows its current state. A ⚙ shortcut opens Xiaomi's own battery saver, Autostart and app info pages.
- **Protected list**: about 30 packages that can cause boot loops are locked (SystemUI, Settings, launcher, Security Center, package installer, Shizuku…).
- Batch actions, a warning before risky selections, and a result report for each package.
- **Language tab** (Android 13+): set the language of any installed app independently of the system language, or reset it to the system default. The picker shows which languages the selected apps actually include translations for.
- **Back up / Restore app list** (menu): saves removed and disabled apps plus Whitelist-tab settings and app languages to a JSON file. Restore shows a preview of only what differs, then re-applies it. Use it after a factory reset, after an OTA update that brings bloat back, or on a second phone.
- **Copy ADB restore script** (menu): a script you can run with `adb shell` to recover from a PC.

## How it works
| Action  | Command (run as shell through Shizuku) |
|---------|-----------------------------------------|
| Remove  | `pm uninstall -k --user 0 <pkg>` |
| Disable | `pm disable-user --user 0 <pkg>` |
| Restore | `cmd package install-existing --user 0 <pkg>` / `pm enable --user 0 <pkg>` |

| Whitelist | `cmd deviceidle whitelist +<pkg>` |
| Autostart | `cmd appops set <pkg> 10008 allow` (MIUI's Autostart op) |
| Lock in Recents | MIUI `ProcessManager.updateApplicationLockedState` via Shizuku (persisted in `settings system locked_apps`) |
| App language | `cmd locale set-app-locales <pkg> --user 0 --locales <tag>` (no `--locales` = reset) |
| No restrictions | `appops RUN_IN_BACKGROUND/RUN_ANY_IN_BACKGROUND allow`, `am set-standby-bucket active`, MIUI PowerKeeper `bgControl=noRestrict` |

Removed apps are uninstalled **for your user only**. The APK stays on `/system`, so the change can be undone in the app, and a factory reset brings everything back.

## Setup on Xiaomi
1. Settings → My device → All specs → tap the OS version 7 times to turn on Developer options.
2. Developer options: turn on **USB debugging**, **USB debugging (Security settings)** and **Wireless debugging**.
3. Install [Shizuku](https://github.com/RikkaApps/Shizuku/releases) and start it with **Wireless debugging**.
4. In Security → Battery, set Shizuku to *No restrictions* so MIUI doesn't kill it.
5. Open Xiaomi Utility Tool and tap **Grant permission**.

## Safety notes
- Start with **Recommended** only.
- Install a replacement keyboard, browser or launcher before you remove the stock one.
- Don't remove `com.xiaomi.xmsf` (Mi Push). On CN ROMs most apps send notifications through it.

## Build
```
./gradlew assembleRelease     # needs Android SDK 34 (set sdk.dir in local.properties)
```
Output: `app/build/outputs/apk/release/app-release.apk`. Release builds are signed with the debug key so you can install them directly. Set up your own `signingConfig` before you publish.

Stack: Kotlin, Jetpack Compose (Material 3), Shizuku API 13.1.5 (UserService), minSdk 26 / targetSdk 34.
