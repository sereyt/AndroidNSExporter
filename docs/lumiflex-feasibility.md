# Lumiflex cloud: предварительная возможность для AndroidNSExporter

Дата анализа: 2027-01-01.  
Изучена актуальная (на дату) ветка Glucy / JugglucoNG: `ctqvva/JugglucoNG`,
HEAD `3bbcec17d` (2026-12-31).

Статус: **исследование, код не начинался**. Ветка для реализации: `feature/lumiflex`
(создать отдельно). Glucy продолжает меняться, поэтому перед реализацией нужно
повторно сверить актуальный HEAD и файлы `Common/src/main/java/tk/glucodata/share/lumiflex/`.

## 1. Вывод

Технически Lumiflex можно добавить как **альтернативное облако только для глюкозы**,
но это не полноценная замена LibreView:

- Lumiflex-облако рассчитано на CGM-сенсоры Lumiflex/AiDex, привязанные в
  официальном приложении;
- Glucy загружает только историю глюкозы; инсулин, еда и события не отправляются;
- для записи нужны серверный `sensorId`, серийный номер сенсора и время старта
  сенсора. Наш экспорт из Nightscout этих данных не имеет — их придётся
  запрашивать/вводить;
- протокол неофициальный, reverse-engineered; используются RSA-ключи
  официального приложения. Возможны поломки и вопросы по условиям использования.

## 2. Что нашлось в Glucy

Основные файлы:

- `Common/src/main/java/tk/glucodata/share/lumiflex/LumiflexCloudClient.kt`
- `LumiflexCloudConstants.kt`
- `LumiflexCloudModels.kt`
- `LumiflexCloudCrypto.kt`
- `LumiflexCloudUploader.kt`
- `LumiflexCloudSettings.kt`
- `LumiflexCloudQueue.kt`
- `docs/lumiflex-cloud-recon.md`
- `docs/superpowers/specs/2026-11-01-lumiflex-cloud-design.md`

### Транспорт

- Base URL: `https://cloud.lumiflex.ru`
- Префикс: `/api-x`
- Заголовки: `version: ru`, `brand: lumi`, `encryption: enabled`,
  `app-info`, `x-token`, `app-version-check`, `Accept-Language`.
- POST-тело шифруется RSA/ECB/PKCS1Padding в `{"encryptData":"..."}`;
  ответы с `encryption: enabled` расшифровываются RSA-приватным ключом.
- Ключи взяты из официального приложения; в документации их не дублируем.

### Авторизация

- `POST /user/loginByPassword` — `userName` + MD5-хэш пароля.
- Ответ содержит `token` и `userId`.
- Есть SMS-регистрация и установка пароля:
  - `/sms/sendRegisterOverseaPhoneVerificationCode`
  - `/user/loginOrRegisterByVerificationCodeWithPhone`
  - `/user/setPassword`
- Refresh-токена нет; при 401 требуется повторный вход.
- Для фонового расписания, вероятно, нужен вход с паролем перед каждым
  запуском либо хранение короткоживущего токена.

### Загрузка CGM

- `POST /cgmRecord/saveCgmRecord`, батч `{"records":[...]}`.
- Поля записи:
  - `frontRecordId = MD5(sensorId + timeOffset)`;
  - `timeOffset` — минуты от старта сенсора;
  - `sensorId` — серверный ID сенсора;
  - `deviceSn` — серийный номер;
  - `glucose` в mg/dL, `appTime`, `appTimeZone`, `appCreateTime`, `dstOffset`;
  - `glucoseIsValid`, `status`, `quality`, `eventWarning`, `deviceStatus`,
    `rawOne/rawTwo/rawVc/rawIsValid`.
- Серверный `sensorId` Glucy получает из списка устройств аккаунта
  (`/cgmDevice/getFirstAndLastDeviceInfo`), сопоставляя по serial.
- Старт сенсора Glucy берёт из локально привязанного сенсора. Нашему приложению
  нужен либо ручной ввод, либо получение этих данных из Nightscout (не гарантировано).
- `userDeviceRegister` в Glucy фактически не используется как обязательный шаг:
  сенсор должен быть привязан официальным приложением.

### Ограничения данных

- Только глюкоза/CGM-записи. Инсулин, еда и события — вне текущей реализации Glucy.
- Не загружать synthetic/unscheduled glucose, если нет уверенности, что это
  настоящие CGM-записи.
- Для Lumiflex может понадобиться отключить текущий downsampling Nightscout
  (сейчас `minIntervalSec` по умолчанию 610 секунд), иначе 5-минутные данные
  станут 10-минутными.

### Возможный обходной путь

В reverse-doc упомянут endpoint глюкометра
`/bloodGlucoseRecord/saveOrUpdateFingerBloodGlucose`, но его payload не
исследован и Glucy его не использует. Это может быть вариант для глюкозы без
CGM-сенсора, но пока не подтверждено; использовать как основной путь нельзя.

## 3. Что придётся изменить в AndroidNSExporter

1. **Профиль**
   - выбор назначения: LibreView или Lumiflex;
   - поля Lumiflex: аккаунт, пароль, серийный номер сенсора, дата/время старта;
   - возможно, ручной `sensorId`, если не удаётся сопоставить serial;
   - скрытие LibreView-полей и типов данных при выборе Lumiflex;
   - включение новых полей в settings export/import и валидацию.

2. **Ядро**
   - `LumiflexClient` на Java: RSA-конверт, заголовки, login, device list,
     saveCgmRecord;
   - модели `CgmRecord`/`LoginModel`, маппинг Nightscout glucose;
   - `frontRecordId`, `timeOffset`, timezone/DST;
   - новый `ExportException.Source.LUMIFLEX`;
   - отказ от отправки инсулина/еды для Lumiflex или явное предупреждение.

3. **ExportEngine**
   - сейчас жёстко завязан на `LvClient`/`LvPayload`;
   - нужно ветвление по destination, общий курсор и общий результат;
   - ручной и плановый экспорт должны использовать один механизм;
   - для Lumiflex — только scheduled glucose и, вероятно, без downsampling.

4. **UI/локализация**
   - селектор облака в редакторе;
   - подсказка про обязательный сенсор в официальном приложении;
   - новая ошибка/статус для Lumiflex;
   - строки в 7 локалях.

5. **Тесты**
   - mock Lumiflex: login, device list, saveCgmRecord, 401/5xx;
   - JVM-тесты `timeOffset`/`frontRecordId`;
   - проверка RSA-конверта;
   - проверка, что инсулин/еда не уходят.

## 4. Вопросы перед реализацией

- Есть ли у пользователя аккаунт Lumiflex и **сенсор, привязанный в официальном
  приложении**?
- Согласен ли пользователь на режим «только глюкоза»?
- Готов ли вручную указывать serial и время старта сенсора?
- Приемлемы ли reverse-engineered протокол и vendor RSA-ключи?
- Нужно ли автоматически определять старт сенсора из Nightscout или оставить
  ручной ввод как основной путь?

## 5. Следующие шаги

1. Повторно проверить актуальный Glucy (могли измениться endpoints/модели).
2. Ответить на вопросы выше.
3. Создать `feature/lumiflex` от `main`.
4. Реализовать core client/crypto/models + mock-тесты.
5. Добавить destination в профиль, export engine, UI, settings transfer.
6. Проверить на реальном аккаунте/сенсоре; без него — только mock.

## 6. Ссылки

- Glucy client: https://github.com/ctqvva/JugglucoNG/blob/3bbcec17d/Common/src/main/java/tk/glucodata/share/lumiflex/LumiflexCloudClient.kt
- Glucy models: https://github.com/ctqvva/JugglucoNG/blob/3bbcec17d/Common/src/main/java/tk/glucodata/share/lumiflex/LumiflexCloudModels.kt
- Glucy design: https://github.com/ctqvva/JugglucoNG/blob/3bbcec17d/docs/superpowers/specs/2026-11-01-lumiflex-cloud-design.md
- Glucy recon: https://github.com/ctqvva/JugglucoNG/blob/3bbcec17d/docs/lumiflex-cloud-recon.md
