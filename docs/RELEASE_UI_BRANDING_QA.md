# PDD Translator — UI & branding acceptance for release 1.0

Branch: `feature/release-polish-v1` — based on `feature/overlay-latency-v1`. UI-only/asset work, no intended changes to the translation engine.

## Implemented in this branch

- Adaptive icon (original neutral dual-chat motif; no Pinduoduo logo/trademark).
- Android 13+ monochrome themed icon, including legacy API-26+ adaptive icon configuration.
- Day/night native Android theme so the permission/revocation dialogs and system bars suit the app theme.
- Clearer, shorter **in-app** Accessibility consent dialog with affirmative choice and visible purpose, data categories and optional screenshot usage.
- Help screen for setup, restricted settings, translation delays, OCR limitations, offline ML Kit, revocation.
- About screen displaying installed version and non-affiliation with Pinduoduo.
- Updated repository documentation; Privacy Policy remains an explicitly unapproved draft.

## Human checks required on the phone

- [ ] Launcher icon renders correctly in circle, squircle and themed-icon mode; no clipping or blank icon.
- [ ] App name and icon display correctly after update, including on Honor.
- [ ] First launch, main status, and basic translation still work with accessibility enabled.
- [ ] Light mode: background, system bars, dialogs, captions, switches and buttons readable.
- [ ] Dark mode: same, including system permission and revocation dialogs.
- [ ] Text scaling 150% / 200%: nav targets and controls fit or scroll; no clipped consent buttons.
- [ ] Consent dialog explains access to visible text, orders, names/addresses and optional screenshots; pressing 'Не согласен' does not open permissions.
- [ ] Consent accepted: Android settings open; on sideload users still get restricted-settings guidance if needed.
- [ ] Help → settings / Accessibility links function correctly.
- [ ] About shows the app's actual installed version rather than an invented 1.0 label.
- [ ] Scroll/page changes and settings retain their previously confirmed translation behavior.
- [ ] App shows no statement that it is officially affiliated with Pinduoduo.

## Before Play publication (NOT completed by this branch)

- [ ] User chooses final application ID; current `com.example.pddtranslator` cannot be treated as final.
- [ ] Decide final commercial name and register/store-check its uniqueness.
- [ ] Produce/store-test 512×512 icon PNG, screenshots and feature graphic from the final visual system.
- [ ] Publish operator-verified Privacy Policy at a public HTTPS URL; include contact information.
- [ ] Confirm ML Kit SDK/network behavior and fill Play Data Safety declarations honestly.
- [ ] Complete AccessibilityService declaration and obtain any required Google review/approval.
- [ ] Secure production upload key and verify signed AAB.
- [ ] Test with a representative set of Android devices including Android 16.
- [ ] Review all third-party licenses and check that published media does not reuse Pinduoduo's branding.

Do not merge PRs or upload AABs just because unit tests and lint pass. This step is a source/UI milestone and still requires a real-device visual review.
