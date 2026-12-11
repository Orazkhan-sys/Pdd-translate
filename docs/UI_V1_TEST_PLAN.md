# PDD Translator UI v1 — acceptance checklist

## Baseline verified by user (old debug UI)
All 6 initial checks passed on a physical phone: first launch, accessibility consent, translation, scrolling/navigation, shopping controls, service stop. This evidence applies to the **old UI**, not the redesign in this branch.

## New UI acceptance (pending)
- [ ] User can open application without cropped controls on Android 11–16.
- [ ] Main screen displays correct service status when active, inactive, and after permission revocation.
- [ ] Button: if Accessibility off, open explicit disclosure then Android Accessibility settings.
- [ ] Button: if Accessibility on, open installed Pinduoduo (or helpful feedback if missing).
- [ ] Revoking permission stops Accessibility, clears diagnostics and returns home.
- [ ] After revocation, accessing translation again requires new affirmative consent.
- [ ] Each settings switch persists and changes the existing translator behaviour.
- [ ] 'Tap whole plate' off permits scrolling on the non-interactive portion of translations.
- [ ] Chinese to Russian ML Kit model status and retry workflow still work.
- [ ] Diagnostics can be cleared and copied, with no customer names/addresses/order text.
- [ ] Normal system back and the in-app back control both return home.
- [ ] Dark/light palette, large accessibility font, horizontal orientation, screen cutouts and system bars have no clipped or blocked controls.
- [ ] Regression test: 10 rapid changes between product details/reviews and back, no stale overlay and no flicker.
- [ ] Regression test: product selection, shopping cart, size/options, and review scroll are not obstructed.
- [ ] Run unit tests, lint, debug APK build, unsigned AAB in CI before any merge.

## Not yet done
- Separate user-facing Privacy Policy webpage for Google Play and correct Data Safety declarations.
- Independent visual design review on actual devices.
- Branding and custom launcher icon.
- Android 16 device validation.
- Final release signing.

No Play publication or monetization is performed in this branch.
