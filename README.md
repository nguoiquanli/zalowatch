# Zalo Watch

LSPosed module for Zalo calls through Android Telecom. Package `cv.nguoiquanli.zalowatch`.

## Setup

1. Download **ZaloWatch.apk** from [Releases](https://github.com/nguoiquanli/zalowatch/releases). Uninstall the old CI debug module before installing the first signed build. Leave Zalo installed.
2. Enable the module for **Zalo** (`com.zing.zalo`) only. Force-stop and reopen Zalo.
3. Open **Cá nhân → Zalo Watch**. When detected, the full remote profile layout is switched to Zalo's native list.
4. Enable debug if needed. Text logs in `Download/ZaloWatch` include versions, hook targets, connection events and audio route types. The simulator reads the switch at launch. Existing files remain after logging is disabled.

## Verification

- Select **Giả lập cuộc gọi** or open the **Zalo Watch** launcher icon, confirm and allow notifications. Choose the Zalo-style address, no address, or the original test number. Select **Thử tên** for a silent identity test without microphone permission. Check whether the watch shows Minh Anh · Thử ZW, the address, or a placeholder. The MA avatar is supplied in the notification only. The test account is always Zalo Watch.
- For audio testing, select **Ghi âm** and allow microphone access. The phone rings for up to 45 seconds. After answering, the simulator plays Blued five times and records microphone input until hangup or 30 seconds. Speak after the fifth tone. Check Download/ZaloWatch/Reply-*.m4a locally. Recording is independent of debug logging. No network calls or recording of real Zalo calls. Debug logs include device names and route types.
- Verify real Zalo calls separately with the phone locked and unlocked. Check the watch controls, two-way audio, remote hangup and Bluetooth routing. A mirrored notification alone does not prove native call integration.

## Compatibility

Android 14+, Zalo 26.11.01+. The APK uses a fixed versionCode of 2147483647. Release versions change versionName only. The gate is enabled on API 34–36 and left unchanged on later Android versions. The host gate affects group calls and audio routing too. Disable the module and restart Zalo to restore default behavior.

The resolver scans base.apk after updates and caches unique matches. Checked statically with 26.11.01 and 26.12.01. Future changes to markers or signatures may prevent detection. Watch behavior requires device testing.

Build with JDK 17, Android SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. Test discovery with `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`.

Profile integration inspired by [ZaloXposed](https://github.com/ElectroHeavenVN/ZaloXposed). This module uses an independent Java DEX scanner.

## Releases

Source changes on main publish signed prereleases. The first version is 1.0.0. Automatic builds increment the highest numeric patch version, including prereleases. Commit subjects since the previous release become the release notes.

Use [Run workflow](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) on main to specify an unused version, choose prerelease or stable, and optionally supply custom notes. A blank version uses automatic numbering. For a stable release after a preview, use a higher version or use a suffixed preview version such as 1.1.0-rc.1 first.

Set repository secrets KEYSTORE_B64 (base64 of the signing keystore), KEYSTORE_ALIAS and KEYSTORE_PASSWORD (same password for store and key). The workflow verifies the signature before uploading the APK directly to Releases.
