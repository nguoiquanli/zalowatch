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
- Watch8 Manager sends the caller and app in separate live fields. For eligible history entries, it copies the caller name and omits the phone-only Zalo account from the outgoing watch copy. The watch controls its own rendering and buttons. It can still show a reference or hide redial on some firmware.
- The selected row must match a call recorded by this installation of Zalo under the current login. Samsung Phone, Watch8 Manager and the phone's Bluetooth HFP service can request Zalo's own voice callback. Recognized requests stop on an invalid or expired binding. Normal phone numbers are never converted into Zalo calls. Some firmware may drop SIP rows or strip the identifier, preventing redial. Group calls and unverified profiles keep Zalo's own address.
- The private Zalo mapping holds up to 64 entries with a 30-day callback window. A timestamp is used only for expiry. The module does not match a phone number, contact name or last call. It issues no cellular fallback.

After upgrading, open Zalo, receive a new call from a known test account, and check the voice button on the new Samsung Recents row. For a first test, disable SIM calling while keeping Wi-Fi and the watch Bluetooth link on. Confirm the other party actually receives a Zalo call. Repeat on the watch. A call screen alone cannot verify the route.

Look for `ZaloWatch Recents` in LSPosed. Look for `phone list buttons=2` on expansion, `phone detail voice ready` in details and `watch copy` on history sync. A callback should produce `request source=`, `Zalo voice handler reached` and an outgoing connection. These messages do not contain the caller or address. If debug was previously enabled, Zalo and Watch8 Manager also log to `Download/ZaloWatch`.

## Compatibility and builds

Android 14+ (API 34), Zalo 26.11.01+. The Telecom gate targets Android 14–16. Dynamic discovery checked with Zalo 26.11.01 and 26.12.01. Recents hooks inspected against One UI 8 Phone 15.9.66.7, Telecom 16 and Watch8 Manager 2.2.17.26120151. The HFP hook requires a compatible phone Bluetooth implementation. SIP display and callback paths require device testing.

Build with JDK 17, SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. Check discovery with `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`. Pushes to main publish signed prereleases. [Manual builds](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) accept a version, prerelease flag and notes. Package `cv.nguoiquanli.zalowatch`, versionCode 2147483647.
