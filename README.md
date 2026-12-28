# Zalo Watch

Phone-only LSPosed module for Zalo calls on Samsung Galaxy Watch. The watch uses its native call screen, controls and audio. No module UI, additional notifications, recording or watch app.

## Install

Install [ZaloWatch.apk](https://github.com/nguoiquanli/zalowatch/releases) on the phone. Enable the following LSPosed scopes and restart the phone.

| App | Package | Purpose |
|---|---|---|
| Zalo | `com.zing.zalo` | Native Telecom connection and verified Zalo callback |
| Watch8 Manager | `com.samsung.wearable.watchuniteplugin` | Separate live caller and app labels, history sync and companion callback |
| Samsung Phone | `com.samsung.android.dialer` | Recents labels, expanded voice action and details card |
| Bluetooth | `com.android.bluetooth` | HFP callbacks if the phone forwards the intact reference |

## Recents preview

**Use only new calls for testing.** Entries created by older versions can still contain telephone numbers and call via SIM. The module leaves existing history and contacts unchanged. Use Zalo's own history for old calls and for any Samsung row that shows a real number or a SIM choice.

- For a verified incoming one-to-one call, the module gives Telecom an opaque SIP address ending in `@z.invalid` before the call is logged or synced. It no longer reads the Zalo profile's phone field. The address is a local reference and never points to a SIP provider. Samsung Phone uses a separate Zalo label for matching entries and provides a native voice button on the expanded row and details card. The module keeps the original reference for routing.
- Watch8 Manager keeps caller and app in separate fields. The watch needs a companion address without an `@` sign. The module encodes the same random reference between two groups of three stars for the live call and the watch's history. It supplies `Zalo` as the formatted label. Firmware that ignores the label may show the reference or hide redial.
- The module intercepts the companion dial command before Samsung launches its cellular call intent. It also handles Bluetooth HFP on compatible phones. Zalo checks the exact reference, signed-in account and local peer. A missing or expired match stops the request. Ordinary telephone numbers are never matched to Zalo contacts.
- Zalo keeps up to 64 private mappings for 30 days. The phone and watch do not need matching address books.

### Device check

1. Restart the phone, open Zalo and receive a **new** one-to-one call. Keep the watch connected over Bluetooth. For the first test, disable cellular calling on both devices. Some watches require an available companion calling account to reach the phone.
2. Check the post-call screen immediately. Wait for history sync, then check the new watch entry separately. Avoid any SIM prompt or ordinary phone number. Verify that the other party receives a **Zalo** call.
3. In LSPosed, look for `ZaloWatch Recents`. With debug enabled, the Zalo and Manager traces also go to `Download/ZaloWatch`. Do not share addresses or contact details.

| Message | Meaning |
|---|---|
| `companion command ready=true` | Watch8 Manager can intercept companion calls |
| `watch copy name=true detached=true framed=true` | Manager prepared a watch-specific history entry |
| `watch payload framed=true formatted=true` | Manager prepared a separate display label |
| `watch command path=… complete=true` | A full reference reached the phone |
| `verified source=watch` or `verified source=bluetooth` | Zalo found the matching session |
| `Zalo voice handler reached` | Zalo handled the callback |

## Compatibility and builds

Android 14+ (API 34), Zalo 26.11.01+. The Telecom gate targets Android 14–16. Dynamic discovery checked with Zalo 26.11.01 and 26.12.01. Recents hooks inspected against One UI 8 Phone 15.9.66.7, Telecom 16 and Watch8 Manager 2.2.17.26120151. The HFP hook requires a compatible phone Bluetooth implementation. Watch display and callback paths require device testing.

Build with JDK 17, SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. Check discovery with `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`. Pushes to main publish signed prereleases. [Manual builds](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) accept a version, prerelease flag and notes. Package `cv.nguoiquanli.zalowatch`, versionCode 2147483647.
