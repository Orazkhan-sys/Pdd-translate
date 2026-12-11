# PDD Translator — этап 6: пакет Google Play Compliance

Дата проверки: 11.12.2026. Ветка: `feature/play-policy-readiness-v1`.
Статус: **подготовка, НЕ отправлено в Google Play, НЕ опубликовано**.

## Пакет документов

1. [AccessibilityService declaration + сценарий видео](ACCESSIBILITY_DECLARATION.md).
2. [Data Safety: матрица данных и незакрытые вопросы](DATA_SAFETY_WORKSHEET.md).
3. [HTML-шаблон публичной Privacy Policy](privacy-policy-template.html) — **не публиковать до заполнения реквизитов и сверки фактов**.
4. Предыдущий технический [аудит](../RELEASE_SECURITY_AUDIT.md).
5. Исходники `AccessibilityDisclosure.kt`, `PublicPrivacyPolicy.kt`, `MainActivity.kt` — уточнение согласия, проверка HTTPS ссылки, показ доступа к политике.

## Что уже сделано в коде

- [x] Отдельное раскрытие доступа Accessibility: назначение, область, потенциальные персональные сведения на экранах Pinduoduo, опциональные снимки и отзыв доступа.
- [x] Отдельная кнопка **«Согласен»**, отдельная **«Не согласен»**; Android settings открываются только после согласия.
- [x] Раздел конфиденциальности дополнен сроком хранения и очисткой локальных данных.
- [x] Поддержка публичной HTTPS ссылки из `R.string.privacy_policy_url`; пустое значение безопасно не открывает придуманный URL.
- [x] Информационный переход к Google Translate из «О приложении», без имитации официального разработчика.
- [x] Тесты текста раскрытия и проверки валидности HTTPS-адреса.

## Необходимые сведения от владельца приложения

- [ ] **Оператор** — настоящее имя/наименование разработчика, которое согласовано с регистрацией в Play Console (ИП/физлицо/организация — решается владельцем).
- [ ] **Контактный email** для политики, обращений и информации разработчика — отдельный адрес, который владелец вправе публиковать.
- [ ] **Постоянный публичный HTTPS URL**, открытый без авторизации и гео-ограничений; HTML, не PDF. Можно использовать GitHub Pages после ручной публикации и проверки адреса.
- [ ] **Дата вступления в силу** и подтверждение готового текста; удалить заглушки и `noindex` из HTML перед публикацией.
- [ ] **Постоянный `applicationId`** и коммерческое название (решение до первой публикации).
- [ ] Решение, на какой аккаунт Play Console и в каких странах будет распространяться платное приложение.
- [ ] Лицензия на приложения и сторонние графические материалы, и исключение вводящей в заблуждение связи с Pinduoduo/Google.

## Остальные обязательные проверки до Google Play

- [ ] **AccessibilityService declaration**: реальное заполнение формы, видео полного сценария, ручная оценка Google.
- [ ] **Data Safety**: сторонние зависимости, сеть, цели сбора данных SDK, категории, точные ответы полей Play Console.
- [ ] **Google Translate attribution**: ML Kit Translation ссылается на правила Google Cloud Translate «в применимой части». Правила требуют пояснять источник машинного перевода и показывать утверждённую атрибуцию рядом с выводимыми результатами. Текущего упоминания Google ML Kit в «О приложении» **может быть недостаточно**. Перед публикацией нужно проверить официально разрешённое обозначение для постоянно видимых поверх другого приложения плашек, без перекрытия покупательских кнопок; не копировать и не перерисовывать логотип Google самостоятельно.
- [ ] **Trader status**: с ноября 2026 Google требует декларацию trader/non-trader; для действующих аккаунтов срок 01.02.2027, новые декларируют при регистрации. Намерение регулярно продавать приложение — важный признак trader. При продаже в ЕЭЗ/Великобритании для individual account могут публично показываться телефон и адрес, необходимо заранее решить вопросы приватности и модели продаж.
- [ ] **Terms of Service**, если выбран статус trader: Google запрашивает ссылку на условия сервиса.
- [ ] **Платный продукт**: определиться — платная загрузка или in-app upgrade (для второго может требоваться Play Billing); продумать механизм доступа, восстановление покупок и тестовые покупки.
- [ ] Обновить `app/build.gradle.kts` с финальными ID/версией, настроить Play App Signing/ключ, проверить подписанный release AAB.
- [ ] Реальное испытание на Android 8, 11, 13, 15 и 16, особенно экран согласия, политику, выход за пределы Pinduoduo и отзыв доступа.
- [ ] Проверить требования к тестированию для конкретного типа Play Console аккаунта; внутреннее тестирование само по себе не гарантирует доступ к production.

## Ссылки на официальные правила

- Accessibility: https://support.google.com/googleplay/android-developer/answer/10964491
- User data / Privacy: https://support.google.com/googleplay/android-developer/answer/10144311
- Data Safety: https://support.google.com/googleplay/android-developer/answer/10787469
- Prominent disclosure: https://support.google.com/googleplay/android-developer/answer/11150561
- ML Kit privacy: https://developers.google.com/ml-kit/android-data-disclosure
- ML Kit Translation attribution: https://developers.google.com/ml-kit/language/translation/translation-terms
- Cloud translation attribution: https://docs.cloud.google.com/translate/attribution
- Trader status: https://support.google.com/googleplay/android-developer/answer/17594752

**Не подавать приложение**, пока в документах есть `[УКАЗАТЬ ...]`, поле `privacy_policy_url` пустое или атрибуция/Accessibility/Data Safety не проверены в релизной сборке.
