# class-size-ratchet

Тест-«храповик» размера Spring-бинов (`@Service`/`@Component`): считает строки, внедряемые зависимости и публичные методы, закрепляет каждое уменьшение в baseline. Библиотека для подключения в тестах других проектов.

## Команды

Нужны Java 25 (см. `pom.xml`) и Maven. Все команды — из корня проекта.

- Сборка с тестами: `mvn clean package` — **проверено**: 13 тестов, `BUILD SUCCESS`.
- Тесты: `mvn --settings settings.xml test` — **проверено**: 13 тестов, 0 падений.
- Один тест: `mvn test -Dtest=ClassSizeRatchetTest` — **проверено**: 13 тестов, `BUILD SUCCESS`.
- Проверка форматирования: `mvn spotless:check` — **проверено**: `BUILD SUCCESS` (дважды). Ранее на тех же файлах падало с нарушениями в 8 файлах; причина не выяснена, файлы в это время не менялись.
- Форматирование: `mvn spotless:apply` — **не запускалась**: нужна только при новых нарушениях.
- Всё вместе: `mvn clean verify -Ddependency-check.skip=true` — **проверено**: 13 тестов, Spotless `check` на этапе `verify` прошёл, `BUILD SUCCESS`.
- Без анализа уязвимостей локально: `-Ddependency-check.skip=true` — **проверено** в команде выше. Без этого флага OWASP-проверка упадёт из-за отсутствия базы.

## Структура

- `src/main/java/ru/advantum/classsize/` — код библиотеки: `ClassSizeRatchet` (точка входа), `ClassSize` (подсчёт метрик), `ClassLimits` (лимиты), `SizeBaseline` (разбор и сверка baseline).
- `src/test/java/ru/advantum/classsize/` — тесты; `fixture/` содержит тестовые бины, на которых проверяется подсчёт. Они намеренно помечены `@Service`/`@Component` — не удалять и не менять их размер.
- `settings.xml` — настройки Maven с внутренними репозиториями; учётные данные берутся из переменных окружения, в файл не класть.
- `pom.xml` — версии плагинов и Spring Boot parent 4.1.2.

## Соглашения

- `spring-context` в `pom.xml` имеет scope `provided`: версию задаёт проект-потребитель, в библиотеку её не тянуть.
- Публичный API — цепочка вызовов на `ClassSizeRatchet.forPackage(...)`; новые опции добавляются в том же стиле.

## Ловушки

- Сборка через внутренний Nexus падает с `PKIX path building failed`, пока JDK не доверяет его сертификату. Исправлять добавлением `--insecure`/отключением проверки TLS не нужно — импортировать корпоративный CA в truststore JDK.
- `sourceRoot` (по умолчанию `src/main/java`) задан относительно рабочего каталога теста: тесты должны запускаться из каталога модуля.
- Мета-аннотации не учитываются: `@RestController` не попадает под `@Component`.
- `verify` включает Spotless (`check`) и OWASP Dependency-Check. Без базы в `/usr/local/dependency-check/data` (см. README) `verify` упадёт — используйте `-Ddependency-check.skip=true`.
- `target/` и `.dependency-check-data` в `.gitignore`.
- README указывает «Java 21+, Maven 3.9.x», а `pom.xml` требует Java 25.
