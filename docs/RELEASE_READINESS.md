# PDD Translator — Release 1.0 readiness

Baseline: Android application v0.5.1. All release work happens in `release/v1.0-prep`; `main` stays unchanged until review and verified checks.

## Build matrix

- Java: 17
- Android Gradle Plugin: 8.13.2
- Gradle: 8.13
- Kotlin Android plugin: 2.0.21 (to re-evaluate after CI validation)
- compileSdk / targetSdk: 36
- minSdk: 26 (Android 8)
- CI: `gradle --no-daemon testDebugUnitTest lintDebug assembleDebug bundleRelease`
- CI debug artifact: testing only; AAB is *unsigned* and **not publishable until signing is configured**.
- Local build: install JDK 17, Android SDK platform 36, Gradle 8.13; invoke the same Gradle tasks from repository root.
- Note: no checked-in Gradle Wrapper yet; add and validate before final 1.0 freeze.

## Release gates (tick only with evidence)

- [ ] CI unit tests pass on API 36 toolchain.
- [ ] Android lint completes without release-blocking errors.
- [ ] Debug APK installation and AccessibilityService behavior tested after API-36 target upgrade.
- [ ] Compatibility tested across Android 11, 13/14, 15 and 16.
- [ ] Prominent in-app Accessibility disclosure and affirmative consent BEFORE navigating to Accessibility Settings.
- [ ] Accessibility access limited to functionality reasonably needed for translation; user can stop the service.
- [ ] Text and screenshots from purchase/address/payment screens are protected, and logs cannot leak sensitive text.
- [ ] Correct user-facing Data Safety declarations and accurate Privacy Policy (after examining actual code / network behavior).
- [ ] No overlay residue across tab changes, dialogs, or leaving Pinduoduo; no flicker or intercepting shopping controls.
- [ ] Regression suite using real Chinese product descriptions, prices, units, and controls.
- [ ] New user-friendly home / onboarding / settings / diagnostics UI, with screen-reader and font-size testing.
- [ ] Original branding and appropriate non-affiliation language for Pinduoduo.
- [ ] Final Android `applicationId` (not `com.example.pddtranslator`) chosen BEFORE first Play release.
- [ ] Production upload key secured separately; release AAB signed and tested with Play App Signing.
- [ ] Repository visibility/license/third-party ML Kit distribution terms reviewed.
- [ ] Release candidate on real devices, no critical P0/P1 defects.

## Known limits and risks

- Accessibility-based text extraction cannot read characters painted inside images; the app does not use OCR.
- Local Google ML Kit may produce unnatural translations of Chinese product jargon; use a quality-controlled domain glossary and test corpus.
- `TapZones.kt` intercepts swipes that begin on expanded-label touch regions; verify the default behavior before shipping.
- Debug snapshots can contain order details, addresses or names; disable/redact by default for consumer builds.
- Android 16 target changes system insets, resizability and other OS behavior; API level alone does not prove compatibility.
- No integrated Google Play Billing, purchase verification or subscription features — monetization is intentionally out of scope for this phase.
- Passing CI is necessary but not sufficient for Play approval: the AccessibilityService declaration will be reviewed by Google.

Official references:
- https://support.google.com/googleplay/android-developer/answer/11926878
- https://support.google.com/googleplay/android-developer/answer/10964491
- https://support.google.com/googleplay/android-developer/answer/10144311
- https://developer.android.com/build/releases/agp-8-13-0-release-notes

## Current change log

- 2026-12-11: Start API-36 toolchain upgrade, introduce automated lint/test/AAB CI, and adjust main screen for system insets.
