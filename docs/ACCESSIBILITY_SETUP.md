# Accessibility first-run setup — Honor and other Android devices

## Why the current process feels long

Android does not allow an app to switch on its own AccessibilityService programmatically. For test APKs installed from GitHub, Android 13+ can additionally restrict Accessibility access. On Honor, the blocking screen may say "Доступ для приложения запрещён"; its App Info screen may show "Приложение ограничено" and an action "Удалить запрет".

These screens belong to Android/Honor, not PDD Translator. The app cannot safely change these settings itself.

## New flow

1. Tap **Включить перевод**.
2. Read the shortened in-app disclosure, then explicitly choose **Согласен** (or **Не сейчас**).
3. If the installer is likely an APK source on Android 13+, the app offers:
   - **Сведения о приложении** — opens this app's exact system App Info screen, with no manual search.
   - **К спецвозможностям** — opens the ordinary Android Accessibility settings when no restriction is present.
4. On Honor, only if prompted: in App Info choose **Приложение ограничено → Удалить запрет**. Other Android versions may have **⋮ → Разрешить ограниченные настройки**. The user decides whether to allow this.
5. When returning from App Info, the app offers a button **Открыть спецвозможности**. The user must manually enable **PDD Переводчик** in Android's system controls.
6. On Google Play installed builds, the extra APK-specific help is generally skipped (but OEM restrictions may still vary).

## Acceptance checks

- [ ] First-time disclosure is concise, readable at large font scale, scrollable when needed, and has a real decline action.
- [ ] Consent rejection opens no system permissions and leaves translation disabled.
- [ ] A testing APK installed on Honor displays APK-specific guidance.
- [ ] Tapping "Сведения о приложении" opens App Info **for PDD Translator**, never the list of all apps.
- [ ] Returning from App Info gives a **user-initiated** button opening the system Accessibility list.
- [ ] "К спецвозможностям" works when the OS does not impose restricted settings.
- [ ] Android can deny Accessibility; the app still behaves safely.
- [ ] After manual access enable, translation still works in Pinduoduo.
- [ ] Withdrawal of consent fully stops Accessibility; a new consent is required before re-enabling.
- [ ] On Google Play installation, the APK-only guide is not automatically shown.
- [ ] API 26–36 compile, Android Lint and unit tests pass.
- [ ] Existing product/scroll/navigation flow continues working without regression.

**Not promised:** removing OS consent, silently enabling Accessibility, bypassing restricted settings or guaranteed direct opening of a specific service's detailed Settings screen.
