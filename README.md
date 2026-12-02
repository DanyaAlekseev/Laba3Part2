# DriveHub

Система учёта и тарификации проката автомобилей (Лабораторная работа №3, часть 2).
Java 17, Maven, Lombok, Datafaker, Stream API, JUnit 5.

## Сборка и запуск

```bash
mvn clean test      # очистка + 11 модульных тестов
mvn package         # сборка fat-jar: target/drivehub-1.0.jar
java -jar target/drivehub-1.0.jar
```

Если в Windows-консоли вместо русских букв «кракозябры»:

```bash
chcp 65001
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -jar target/drivehub-1.0.jar
```

## IntelliJ IDEA

* Установить плагин **Lombok** (обычно уже есть в комплекте).
* Settings -> Build, Execution, Deployment -> Compiler -> Annotation Processors -> **Enable annotation processing**.

## Структура

```
src/main/java/org/drivehub
  Main.java                 - запуск: генерация, аналитика, оплата, демо ошибок
  billing/RentalManager     - "база" (HashMap) + Stream-аналитика
  model/                    - Car, PersonalCar, CorporateCar, Insurance, PromoCode
  exception/                - исключения (@StandardException)
  service/, service/impl/   - уведомления (@Slf4j)
  util/RentalDataGenerator  - Datafaker, 50 клиентов
src/test/java/org/drivehub
  model/CarPricingTest      - расчёт цен, исключения
  billing/RentalManagerTest - Stream API, исключения, оплата
```
