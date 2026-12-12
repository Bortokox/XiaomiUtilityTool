![Xiaomi Utility Tool](docs/banner.png)

# Xiaomi Utility Tool

An Android app that uses **Shizuku** to debloat **Chinese (CN) MIUI / HyperOS** ROMs on Xiaomi, Redmi and POCO phones. You don't need root or a PC.

## Features
The app is organised in four sections (bottom bar), each with a short explanation at the top:

| Section | Contains |
|---|---|
| **Apps** | Debloat (curated bloat list with Quick select presets) · All apps · Removed (restore) |
| **Control** | Background (whitelist, Autostart, no restrictions, lock in Recents) · Permissions (incl. firewall) · Channels (notification channels) · Language (per app) |
| **Translate** | On-screen translator · notification translator · phrasebook · APK translator |
| **System** | Global ROM (Google setup checklist, system language, region, notifications, network) · Ads & privacy (ad killer, Private DNS) · Tools (re-apply after system updates, automatic backup, default apps, display, hidden settings) |

Setup wizard, activity log, install APK, backup/restore and help are in the ⋮ menu. Translate works even before Shizuku is connected.

- **Setup wizard**: opens on first launch (and any time from ⋮ or the Tools tab). Six optional steps: app language → connect Shizuku → remove the apps rated Recommended (each with its "If removed" note, plus replacement suggestions) → ad killer with AdGuard DNS → Google services fix-all and messenger notifications → region.
- **Activity log**: ⋮ → Activity log lists every change the app makes on the phone (removals, freezes, background settings, firewall, app and system languages, Private DNS, network servers, notification channels, permissions, installs, display tweaks…) grouped by day, with the result of each. Most entries have **Undo** (restores the app, reverts the setting or brings back the previous language / DNS / channel level); the undo is logged too. Filter failed entries, copy the log as text, or clear it. Kept on the phone (last 2000 entries).
- **Replacement suggestions**: after removing a Chinese or Xiaomi app the app suggests global alternatives you don't have yet (Mi Browser → Chrome / Firefox, Baidu / Sogou keyboard → Gboard / SwiftKey, QQ Music → YouTube Music / Spotify, Amap → Google Maps, Mi Wallet → Google Wallet, WPS → Google Docs / Microsoft 365, XiaoAi → Google…) and opens them on Google Play. The ⓘ details show them too.
- **Bloatware tab**: a curated list of about 100 CN-ROM packages (ads and analytics, preinstalled Taobao/Douyin/Baidu…, Xiaomi apps, Chinese keyboards, gaming services). Each one is rated **Recommended / Advanced / Expert / Unsafe**. The tab only lists packages that are actually installed.
- **All apps tab**: remove or disable any other app, with a search box.
- **Removed tab**: restore anything you removed or disabled.
- **Whitelist tab**: pick apps and turn on **battery optimization whitelist**, **Autostart** and **No battery restrictions** and **Lock in Recents** in one go (or revert). Each app shows its current state. A ⚙ shortcut opens Xiaomi's own battery saver, Autostart and app info pages.
- **What removing does**: every one of the 90 known apps has a description and an "If removed: …" note (English and Polish), colour-coded by risk. ⓘ opens details, safety level and how to undo; apps outside the list get a general note (installed app vs. unknown system component, with a web search shortcut). The removal confirmation lists the effect of each selected app. Descriptions live in `bloatlist.json` (fields `description_pl`, `impact`, `impact_pl`), bundled in the APK and updated online.
- **App language**: ⋮ → Language · Język switches the interface between English, Polish and the phone's language (Android 13+ uses the system per-app language). Phones with a Chinese system language get English.
- **Protected list**: about 30 packages that can cause boot loops are locked (SystemUI, Settings, launcher, Security Center, package installer, Shizuku…).
- Batch actions, a warning before risky selections, and a result report for each package.
- **Language tab** (Android 13+): set the language of any installed app independently of the system language, or reset it to the system default. The picker shows which languages the selected apps actually include translations for.
- **Permissions tab**: see which sensitive permissions each app holds, and allow or deny them for many apps at once. **Deny sensitive** locks down location, camera, microphone, contacts, phone, SMS, call log, calendar, files, sensors, clipboard reading and MIUI's background pop-ups / lock-screen display in one tap.
- **Presets** on the Bloatware tab: **Safe**, **Balanced** or **Aggressive** select the matching apps in one tap.
- **Freeze**: suspend apps (`pm suspend`) instead of removing them; they stay installed but can't run. Unfreeze from the Removed tab.
- **Firewall**: block internet access per app (Permissions tab → Internet), no VPN or root. Android clears the rules at reboot; the app re-applies them when you open it.
- **Google setup checklist**: checks Play services and Play Store (installed, turned on, version), a Google account (only the count is read), background permission for Google services, their runtime permissions (location, contacts, phone, notifications, Bluetooth…), location, Google backup and network servers. One tap fixes everything that can be fixed through Shizuku (restore packages, whitelist/Autostart/no restrictions, `pm grant`, `bmgr enable` + Google transport, Google network servers); account and location open the right Settings screen.
- **Notification channels**: every app's channels in one list with Chinese names translated (phrasebook, plus the offline model when downloaded). Switch channels off one by one, mute a whole app, or "Mute promotional channels" to silence everything that looks like ads, recommendations or news. The previous level is remembered and restored when a channel is switched back on. Tap a channel for its system settings page.
- **Automatic backup**: daily or weekly, writes the snapshot as a regular backup file to a folder you choose (e.g. one synced to the cloud), keeps the last 3/5/10 automatic files and never touches other files. Restore with ⋮ → Restore app list.
- **Ad killer**: switches off MIUI's system ads and trackers in one tap. Removes the ad / analytics components (MSA, analytics and A/B testing, content feeds and Taplus, Quick Apps, wallpaper carousel, feedback uploaders) and blocks internet for system apps that show downloaded ads (Cleaner; optionally File Manager, Music, Video, Themes). Optionally also switches Private DNS to AdGuard. "Bring back" undoes it. The firewall refuses packages that share a UID with other system packages, so a block can never take core system components offline.
- **Private DNS presets**: ad blocking (AdGuard, Mullvad Adblock), family, malware blocking (Quad9, Cloudflare Security) and unfiltered (Cloudflare, Google, Mullvad) servers, or any custom hostname (e.g. NextDNS). Every server is tested over DNS-over-TLS (port 853, certificate checked) before it is applied, so a server your network blocks can't leave the phone without internet. "Test speed" measures all of them.
- **Re-apply after system updates**: the app keeps a snapshot of your changes (removed / disabled apps, background settings, app languages, Private DNS and network settings) for the current system build. HyperOS / MIUI updates often bring removed apps back or reset settings; on the first start after an update a banner lists what was undone and re-applies it in one tap. Optional notification after the first boot on the new build (needs Autostart for this app on MIUI). Backups now include these system settings too.
- **Tools tab**: default apps (launcher, browser, SMS, phone, keyboard), animation speed, refresh rate, screen density, Google services status and enable, and shortcuts to hidden Xiaomi / Android settings screens.
- **Online bloat list**: the app downloads [`bloatlist.json`](bloatlist.json) from this repo's `main` branch, so the list can be improved without a new APK (built-in list as fallback). Pull requests welcome.
- **Update check**: the app tells you when a newer GitHub release is available.
- **APK installer** (menu, or "Open with" from a file manager): installs `.apk`, split bundles (`.apks`, `.xapk`, zip of APKs, including XAPK OBB data) through Shizuku, skipping MIUI's installer, security scan and timers.
- **Back up / Restore app list** (menu): saves removed and disabled apps plus Whitelist-tab settings and app languages to a JSON file. Restore shows a preview of only what differs, then re-applies it. Use it after a factory reset, after an OTA update that brings bloat back, or on a second phone.
- **Copy ADB restore script** (menu): a script you can run with `adb shell` to recover from a PC.
- **Translate tab**:
  - **On-screen translator**: an accessibility service with a floating 译 button. Tap it and the Chinese text on screen is translated on the device (Google ML Kit, offline after a one-time model download of about 30 MB per language) and drawn over the original. Works over any app, including Xiaomi system apps, and changes nothing in them. Shizuku turns the service on, which avoids Android 13's "restricted setting" block for sideloaded apps.
  - **Notification translator**: notification access lets the app post a translated copy of notifications that contain Chinese (tap it to open the original's screen); optionally hides the Chinese original. Offline, ongoing notifications are skipped.
  - **MIUI phrasebook**: [`phrasebook.json`](app/src/main/assets/phrasebook.json) holds checked translations of common MIUI/HyperOS terms (English and Polish so far), used before machine translation by all translators. The app downloads the latest version from `main` once a day, so corrections need no new APK. Pull requests with fixes or new languages are welcome.
  - **Translate APK (experimental)**: translates the Chinese strings in an app's resources (`resources.arsc`, layouts, manifest labels), keeps format strings intact and builds a copy re-signed with a key kept in this phone's Android Keystore. Because the signature changes, installing it uninstalls the original first (its data is lost), and store updates stop. The original APK is kept so it can be restored. Only for apps you installed. Text in the code or from the server isn't translated, and apps that check their own signature may refuse to run.
- **Global tab**: makes a China ROM behave more like a global one:
  - **System language**: set the phone's language to one the ROM's list doesn't offer (China ROMs usually show only Chinese and English), plus first day of week and temperature unit (Android 14+) and 12/24-hour time. Runs Android's own locale update as the shell user through Shizuku (`app_process`), no root.
  - **Region**: sets the phone's country (Poland, Germany, UK, US… instead of China) while keeping the language and regional formats, so the Play Store, formats and apps that read the system locale see your country. Shows the ROM region (`ro.miui.region`) too: Xiaomi apps that use it keep seeing CN, which only a global ROM changes. "Region settings" opens the ROM's region screen (or Android's regional preferences).
  - **Notifications for global apps**: puts Google Play services and installed messengers (WhatsApp, Telegram, Messenger, Gmail…) on the battery whitelist, with Autostart and no battery restrictions, so Google push (FCM) notifications arrive on time.
  - **Network services**: switches the internet check (captive portal) and time server (NTP) from Chinese servers to Google's, as on global ROMs. One tap restores the ROM defaults.
- **Translations**: English and Polish. The app follows the phone's language; on Android 13+ you can also pick it per app in system settings (Apps → Xiaomi Utility Tool → Language). Strings live in `app/src/main/res/values*/strings.xml`. Pull requests with new languages are welcome (add the locale to `res/xml/locales_config.xml` too).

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
| Permissions | `pm grant` / `pm revoke`, `cmd appops set <pkg> READ_CLIPBOARD`, MIUI ops `10021` (background pop-ups) and `10020` (lock screen) |
| Freeze | `pm suspend` / `pm unsuspend` |
| Firewall | `cmd connectivity set-chain3-enabled true`, `cmd connectivity set-package-networking-enabled false <pkg>` |
| Default apps | `cmd role add-role-holder`, `ime set` |
| Private DNS | `settings put global private_dns_specifier` / `private_dns_mode` (after a TLS test to port 853) |
| Region | system locale with the country replaced (`Locale.Builder().setRegion`), applied like the system language |
| Activity log | `files/activity.jsonl` in the app's private storage; Undo runs the opposite action |
| Update check | compares `Build.FINGERPRINT` with the snapshot's build |
| Notification channels | `INotificationManager.getNotificationChannelsForPackage` / `updateNotificationChannelForPackage`, run as the shell user with `app_process` (needs `STATUS_BAR_SERVICE`, which the shell holds) |
| Google backup | `bmgr enable true`, `bmgr transport com.google.android.gms/.backup.BackupTransportService` |
| Display | `settings put global *_animation_scale`, `wm density`, `settings put system peak_refresh_rate` / `min_refresh_rate` |
| Install APK | `pm install-create` → `pm install-write` (each split) → `pm install-commit` |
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

## Download

Every push to `main` / `develop` builds the APK with GitHub Actions: open the **Actions** tab, pick the run, and download the APK from **Artifacts**. Pushing a tag like `v1.7` also publishes a **Release** with the APK attached.

### Release signing

Android only installs an update over an app signed with the same key. Without a key, CI signs every build with a temporary debug key, so each build has to be installed fresh. To get updatable builds, create a keystore once and add it as repository secrets (**Settings → Secrets and variables → Actions**):

```
keytool -genkeypair -keystore release.jks -alias xut -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.jks   # paste the output into SIGNING_KEYSTORE_BASE64
```

| Secret | Value |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | base64 of `release.jks` |
| `SIGNING_STORE_PASSWORD` | keystore password |
| `SIGNING_KEY_ALIAS` | `xut` (or the alias you chose) |
| `SIGNING_KEY_PASSWORD` | key password |

Keep `release.jks` and its passwords safe: losing them means users must uninstall to update.

Official builds are signed with the certificate below. Check an APK with `apksigner verify --print-certs`:

```
SHA-256: 30:89:4F:C5:63:77:39:35:ED:4E:4C:0C:52:46:2A:DD:1A:E1:63:FB:D5:95:58:07:17:88:87:FF:D3:DF:36:AA
```

## Build
```
./gradlew assembleRelease     # needs Android SDK 34 (set sdk.dir in local.properties)
```
Output: `app/build/outputs/apk/release/app-release.apk`. Release builds are signed with the debug key so you can install them directly. Set up your own `signingConfig` before you publish.

Stack: Kotlin, Jetpack Compose (Material 3), Shizuku API 13.1.5 (UserService), minSdk 26 / targetSdk 34.
