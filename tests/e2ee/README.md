# Тест криптосхемы Ynnochat

`E2eeRoundTrip.java` повторяет на обычной JVM логику `CryptoManager.kt`:

- Tink ECIES P-256 оборачивает случайный ключ чата для обоих участников;
- AES-256-GCM шифрует и расшифровывает сообщение;
- подмена шифротекста обнаруживается (GCM tag);
- «код безопасности» (SHA-256 от двух публичных ключей) не зависит от порядка
  ключей, состоит из 12 групп по 5 цифр и меняется при другом ключе.

## Запуск

Нужны JDK 17 и три jar-файла (версии из проекта):

- `tink-android-1.13.0.jar`
- `protobuf-java-3.22.3.jar`
- `gson-2.10.1.jar`

Пример (пути замените на свои):

```bash
javac -cp "tink-android-1.13.0.jar;protobuf-java-3.22.3.jar" -d out E2eeRoundTrip.java
java -cp "out;tink-android-1.13.0.jar;protobuf-java-3.22.3.jar;gson-2.10.1.jar" E2eeRoundTrip
```

Ожидаемый результат:

```
...
ok — код меняется при другом ключе собеседника
E2EE round-trip: OK
```

Серверная часть проверяется скриптом `server/scripts/crypto-test.sh`.
