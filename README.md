# Zalo Watch

LSPosed module for incoming Zalo calls on Samsung Galaxy Watch. Install **[ZaloWatch.apk](https://github.com/nguoiquanli/zalowatch/releases)** on the phone only. The watch uses its built-in call screen, controls and Bluetooth audio.

## Setup

1. Enable Zalo Watch in LSPosed for **Zalo** (`com.zing.zalo`) and **Watch8 Manager** (`com.samsung.wearable.watchuniteplugin`).
2. Restart the phone, reconnect the watch and open **Zalo → Cá nhân → Zalo Watch**. The module uses Zalo's native profile list for this entry.
3. Make an incoming Zalo call from a second account. Check the name while ringing and after answering. Reopen the panel to check the last real call. The standalone simulator has a separate status.

If upgrading from 1.0.9, the optional watch application can be uninstalled. The phone no longer uses it.

## Caller information

Zalo normally supplies a name and a `Zalo:Call` address. When no number is available, the module adds “ · Zalo” to the caller label sent to Samsung. Only the watch decides how the app badge is drawn. Group calls may have a generic label.

**Dùng số điện thoại từ hồ sơ Zalo** is off by default. Enable it to let Telecom and connected devices see an available phone number for an incoming one-to-one call. This may expose the number to call history or callback actions. The module checks the call ID, peer ID, name and request age against the local Zalo profile. If the fields are missing or ambiguous, it keeps the original address. It never uses the test number for real calls.

Samsung’s primary caller message has no avatar field. The watch may find a photo from a synced contact if it receives the matching number. No contacts are created or modified. Contact pictures, the app badge and caller display depend on the watch firmware.

## Test and debug

Open **Zalo Watch** on the phone and select **Thử tên**. The simulator has a separate Telecom account. **Đối chiếu nguồn tên** uses a reserved test number, **Số đã lưu trong danh bạ** accepts a synced number and **Kiểu Zalo** exercises a numberless address. No call is dialed. Do not call back a test number. The MA image is only in the phone notification.

**Ghi âm** is a separate, opt-in simulation. After answering, the phone plays the supplied test clip five times and records microphone input until hangup or 30 seconds in `Download/ZaloWatch/Reply-*.m4a`. Real calls are never recorded by this module.

**Ghi log debug** writes diagnostic files to `Download/ZaloWatch`. Normal operation does not require debug. The last status reports Telecom matching, watch requests and Samsung dispatch. It cannot confirm what was rendered. Simulator logs can include Bluetooth device names.

## Compatibility and builds

Android 14+ (API 34), Zalo 26.11.01+. Dynamic discovery was checked with Zalo 26.11.01 and 26.12.01. The Telecom gate is enabled on Android 14–16. Samsung integration relies on Watch8 Manager internals inspected in 2.2.17.26120151. Device testing of simulator modes does not verify real calls.

Build with JDK 17, SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. Test host discovery with `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`.

Source changes on main publish a signed prerelease. [Run workflow](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) accepts an optional version, prerelease flag and notes. The package is `cv.nguoiquanli.zalowatch`, versionCode 2147483647. Signing uses KEYSTORE_B64, KEYSTORE_ALIAS and KEYSTORE_PASSWORD. Releases include the APK and SHA-256.

Profile integration inspired by [ZaloXposed](https://github.com/ElectroHeavenVN/ZaloXposed).
