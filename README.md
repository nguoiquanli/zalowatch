# Zalo Watch

LSPosed module for Zalo calls through Android Telecom. Package `cv.nguoiquanli.zalowatch`.

## Setup

1. Download **ZaloWatch.apk** from [Releases](https://github.com/nguoiquanli/zalowatch/releases). Uninstall the old CI debug module before installing the first signed build. Leave Zalo installed.
2. Enable the module for **Zalo** (`com.zing.zalo`) and **Watch8 Manager** (`com.samsung.wearable.watchuniteplugin`) in LSPosed. Reboot the phone and check that Galaxy Wearable is connected.
3. Open **Cá nhân → Zalo Watch**. When detected, the full remote profile layout is switched to Zalo's native list.
4. Enable debug if needed. Text logs in `Download/ZaloWatch` include versions, hook targets, connection events and audio route types. The simulator reads the switch at launch. Existing files remain after logging is disabled.

## Verification

The phone sends the allowed incoming caller name and state to the scoped Samsung plugin. The plugin uses Samsung’s primary caller info channel to the paired watch. No contact writes or watch APK required. This integration depends on Samsung internal methods. Tested signatures were inspected in Watch8 Manager 2.2.17.26120151. Verify on hardware with debug enabled. Look for WatchLink, Manager source, then Manager dispatch in separate logs. Dispatch does not confirm watch rendering. Concurrent calls can only be detected when visible to the plugin or the module.

- Select **Giả lập cuộc gọi** or open the **Zalo Watch** launcher icon, confirm and allow notifications. Choose the Zalo-style address, no address, or the original test number. Select **Thử tên** for a silent identity test without microphone permission. Check whether the watch shows Minh Anh · Thử ZW, the address, or a placeholder. The MA avatar is supplied in the notification only. The test account is always Zalo Watch.
- For audio testing, select **Ghi âm** and allow microphone access. The phone rings for up to 45 seconds. After answering, the simulator plays Blued five times and records microphone input until hangup or 30 seconds. Speak after the fifth tone. Check Download/ZaloWatch/Reply-*.m4a locally. Recording is independent of debug logging. No network calls or recording of real Zalo calls. Debug logs include device names and route types.
- Verify real Zalo calls separately with the phone locked and unlocked. Check the watch controls, two-way audio, remote hangup and Bluetooth routing. A mirrored notification alone does not prove native call integration.

### Separate caller notification

In Zalo Watch settings inside Zalo, **Thử thẻ tên từ Zalo** posts a sample directly from Zalo without opening another app. Enable notifications for Zalo in Galaxy Wearable. The optional **Báo riêng tên người gọi Zalo** switch is off by default. It sends a private notification with the allowed display name while an incoming Telecom connection rings. This can expose the caller name to connected notification readers. It does not delay real calls or replace Samsung’s call screen. Delivery and visibility depend on wearable settings.

The standalone simulator defaults to a separate notification four seconds before ringing. Enable Zalo Watch notifications for this test. Its notification is independent of Zalo's.

### Caller identification

Choose **Đối chiếu nguồn tên** and **Thử tên**. The test sends separate labels for the Telecom caller (Minh Anh · Thử ZW), requested phone account (ZW Account), status (ZW Status), subject (ZW Subject) and notification (ZW Notice). Android may replace a self-managed account label with the app name. Only the watch screen can confirm what it renders.

For **Số đã lưu trong danh bạ**, enter a test number already synced to the watch. Use a contact whose name differs from the labels above. This creates an incoming simulation only. The simulator sends the number to local Telecom and the notification system, does not request contacts access and omits the number from its diagnostic log. Do not use callback actions on a test number.

## Compatibility

Android 14+, Zalo 26.11.01+. The APK uses a fixed versionCode of 2147483647. Release versions change versionName only. The gate is enabled on API 34–36 and left unchanged on later Android versions. The host gate affects group calls and audio routing too. Disable the module and restart Zalo to restore default behavior.

The resolver scans base.apk after updates and caches unique matches. Checked statically with 26.11.01 and 26.12.01. Future changes to markers or signatures may prevent detection. Watch behavior requires device testing.

Build with JDK 17, Android SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. Test discovery with `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`.

Profile integration inspired by [ZaloXposed](https://github.com/ElectroHeavenVN/ZaloXposed). This module uses an independent Java DEX scanner.

## Releases

Source changes on main publish signed prereleases. The first version is 1.0.0. Automatic builds increment the highest numeric patch version, including prereleases. Commit subjects since the previous release become the release notes.

Use [Run workflow](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) on main to specify an unused version, choose prerelease or stable, and optionally supply custom notes. A blank version uses automatic numbering. For a stable release after a preview, use a higher version or use a suffixed preview version such as 1.1.0-rc.1 first.

Set repository secrets KEYSTORE_B64 (base64 of the signing keystore), KEYSTORE_ALIAS and KEYSTORE_PASSWORD (same password for store and key). The workflow verifies the signature before uploading the APK directly to Releases.
