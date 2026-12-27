# Zalo Watch

Phone-only LSPosed module for Zalo calls on a Samsung Galaxy Watch. The watch keeps its native incoming screen, controls and Bluetooth audio. There is no launcher, settings row, simulator, recording or extra notification.

## Setup

1. Install [ZaloWatch.apk](https://github.com/nguoiquanli/zalowatch/releases) on the phone.
2. Enable **Zalo** (`com.zing.zalo`), **Watch8 Manager** (`com.samsung.wearable.watchuniteplugin`) and **Phone** (`com.samsung.android.dialer`) in the module's LSPosed scope. Restart the phone and reconnect the watch.
3. Open Zalo and receive a new one-to-one voice call. Test the voice button in Samsung Phone → Recents with a known test contact. Verify the other device rings in Zalo. An outgoing screen alone does not confirm delivery.

## Recents preview

Zalo Watch asks Android to log calls under Zalo's own self-managed phone account. For one-to-one calls it checks the request ID, peer ID, profile name and number before passing an available number to Telecom. This can expose it to system history and connected devices. Existing settings for sharing the number are respected. New installations use the verified number by default. A hidden number or a group call can still show a name on the watch without supporting redial.

- **Phone** — The Recents voice action identifies the selected Zalo service and exact call timestamp. Zalo checks the signed-in account and local peer before invoking its own voice callback. An identified Zalo action with a missing binding stops there.
- **Watch** — Watch8 Manager can give a verified row a unique, non-numeric address ending in `@zalo.invalid` in the watch copy only. It may appear in the watch details. Callback requires the firmware to return this address intact through Manager. A Bluetooth path that forwards only a regular phone number cannot identify a Zalo call.
- **Limits** — No matching by last SIM number, contact name or number alone. Untagged rows and other dial paths retain normal Samsung behavior and may call via SIM. Old entries are not rewritten. Only test newly identified Zalo rows. Existing Zalo history and contacts stay untouched.

Private records are limited to 64 timestamps per host. Callbacks expire after 30 days or when the Zalo account changes. Zalo stores the account and peer IDs locally. Manager stores opaque references. No call audio is recorded. Look for `ZaloWatch` in LSPosed logs. If debug was enabled before upgrading, detailed logs still go to `Download/ZaloWatch` in the Zalo and Manager processes.

## Compatibility and builds

Android 14+ (API 34), Zalo 26.11.01+. The Telecom gate targets Android 14–16. Dynamic discovery checked against 26.11.01 and 26.12.01. Samsung integration was inspected on One UI 8 with Phone 15.9.66.7 and Watch8 Manager 2.2.17.26120151. Other Samsung layouts can skip the Recents hook. Live incoming calls were confirmed on Galaxy Watch8 Classic with the previous build. Both callback paths still require device testing.

Build with JDK 17, SDK 36 and Gradle 8.11.1 using `gradle assembleDebug`. To check dynamic discovery run `java src/main/java/cv/nguoiquanli/zalowatch/Discovery.java /path/to/base.apk`. Source changes on main publish a signed prerelease. [Manual builds](https://github.com/nguoiquanli/zalowatch/actions/workflows/build.yml) accept a version, prerelease flag and release notes. Package `cv.nguoiquanli.zalowatch`, versionCode 2147483647.
