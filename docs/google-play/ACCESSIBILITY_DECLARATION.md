# PDD Translator — подготовка AccessibilityService Declaration (Google Play)

Статус: **черновик, не отправлен в Google Play Console**. Проверено по официальной документации 11 декабря 2026 года.

## Классификация

PDD Translator использует AccessibilityService для отображения русского перевода поверх китайского и английского текста Pinduoduo. Он не разрабатывается специально для людей с инвалидностью.

- **НЕ выставлять** `isAccessibilityTool=true`: это не соответствует основной цели продукта.
- Требуются декларация AccessibilityService, отдельное заметное раскрытие доступа в приложении и утвердительное согласие до перехода к Android Settings.
- Повторно подавать декларацию, если меняется использование Accessibility API.

## Черновик описания для поля «Why does your app need to use Accessibility Services API?»

English (для формы Play Console):

> PDD Translator is a user-activated, independent translation utility for the Pinduoduo shopping application. The AccessibilityService reads the accessible on-screen text, node positions and visible UI structure of Pinduoduo to place Russian translations over Chinese or English labels. When the user opts into original-style formatting, the service may temporarily capture the current Pinduoduo screen to sample text colors and backgrounds. The app does not automatically click buttons, place orders, make payments, or perform actions on behalf of the user. Translation is performed on the device using a curated glossary and ML Kit. The service is disabled when the user revokes consent. The product is not an accessibility tool for people with disabilities.

Выбор цели API: **App functionality**. Другие цели не заявлять, если они не появятся в коде.

## Раздел «Do you collect/share personal or sensitive data using Accessibility?»

**НЕ ОТВЕЧАТЬ АВТОМАТИЧЕСКИ «No».** Приложение **получает доступ** к тексту и структуре экранов: в Pinduoduo могут присутствовать имена, адреса, телефон, история заказов. По текущей реализации эти тексты обрабатываются на устройстве; собственного сервера отправки текстов нет.

Термин `collect` для Data Safety определяется передачей за пределы устройства. Однако декларация Accessibility запрашивает свою классификацию; окончательный ответ и дальнейшие поля нужно уточнить по фактическому обращению с данными и актуальному интерфейсу консоли. Факт доступа к именам/адресам в prominent disclosure и privacy policy **уже раскрываем**, независимо от ответа на форме.

Особенно тщательно проверить:
- Screens Pinduoduo с адресами, телефоном, историей заказов.
- Получение скриншотов для функции оформления.
- SDK ML Kit (техническая телеметрия Google, не содержание экранов согласно SDK-документации).
- Не появляются ли в зависимостях новые SDK с передачей текста/скриншотов.

## Готовый сценарий видеодемонстрации для Play Console

Записывать на **тестовом аккаунте/контенте без реальных персональных данных**. Не показывать реальные адреса, телефоны, платежи, коды.

1. Показать запуск PDD Translator и экран с кнопкой «Включить перевод».
2. Нажать «Включить перевод»: в кадре целиком отдельно раскрытие AccessibilityService (если не помещается — прокрутить медленно).
3. Показать путь **отказа**: нажать «Не согласен»; разрешение Android не открывается, перевод не включается.
4. Повторно нажать «Включить перевод»: снова показать полное раскрытие.
5. Нажать «Согласен», затем самостоятельно включить службу в системных специальных возможностях Android.
6. Открыть Pinduoduo, показать русские переводы поверх китайского и английского текста.
7. Быстро переключить страницу и вернуться — продемонстрировать, что служба работает в ограниченном контексте.
8. Вернуться в PDD Translator, выбрать «Отключить перевод и отозвать согласие», подтвердить, что наложение исчезло.
9. Если система ограничивает sideload Accessibility — для демонстрации лучше использовать установку из Play internal testing, а не пытаться обходить ограничение Android.

Видео должно ясно показывать **раскрытие, отказ, согласие и ключевую функцию**. Добавить краткие субтитры на английском, если русский интерфейс неясен проверяющему.

## Источники
- https://support.google.com/googleplay/android-developer/answer/10964491
- https://support.google.com/googleplay/android-developer/answer/11150561

## Release-gate
- [ ] Реальный ввод и ответы в Play Console сверены с актуальной версией APK/AAB.
- [ ] Видео записано и загружено / привязано в декларации.
- [ ] Первая установка и отказ/согласие проверены на Android.
- [ ] Google Play review получен. Само наличие этого файла **не означает одобрение**.
