# class-size-ratchet

Тест-«храповик» размера Spring-бинов. Не даёт классам `@Service`/`@Component` разрастаться и закрепляет
каждое уменьшение.

Для каждого класса считаются три метрики:
- строки исходного файла;
- внедряемые зависимости: параметры самого длинного конструктора плюс поля и методы с `@Autowired`.
  Это прямой показатель числа обязанностей;
- публичные методы.

Правила:
- новые классы ограничены лимитами по умолчанию: 600 строк, 10 зависимостей, 25 публичных методов
  (`ClassLimits.DEFAULT`);
- существующие нарушители записаны в baseline со своими текущими значениями;
- класс вырос сверх baseline → тест падает: «вынесите ответственность в отдельный класс»;
- класс уменьшился → тест падает и печатает новую строку baseline: улучшение нужно зафиксировать;
- класс из baseline удалён или переименован → тест падает и просит удалить запись.

Проверяются только классы, прямо помеченные аннотацией. Мета-аннотации не учитываются, поэтому
контроллеры, конфигурации и репозитории в проверку не попадают. Тестовые бины тоже отсекаются:
учитываются только классы с исходником в `src/main/java`.

## Подключение

Gradle:

```kotlin
testImplementation("ru.advantum.commons:class-size-ratchet:0.0.1-SNAPSHOT")
```

Maven:

```xml
<dependency>
    <groupId>ru.advantum.commons</groupId>
    <artifactId>class-size-ratchet</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <scope>test</scope>
</dependency>
```

Spring (`spring-context`) библиотека не тянет: берётся версия проекта. Работает со Spring 6 и 7.

## Использование

```java
class ServiceClassSizeTest {

    @Test
    void serviceClassesDoNotGrow() {
        ClassSizeRatchet.forPackage("ru.advantum.atms")
                .baseline("size-baseline.properties")
                .assertNoViolations();
    }
}
```

`src/test/resources/size-baseline.properties`:

```properties
# fully.qualified.ClassName=строки,зависимости,публичные методы
ru.advantum.atms.service.EdoOrchestrationService=3899,20,48
```

Настройки:

| Метод | По умолчанию | Назначение |
|---|---|---|
| `baseline(String)` | нет, baseline пуст | ресурс baseline на classpath |
| `limits(ClassLimits)` | `600, 10, 25` | лимиты для классов вне baseline |
| `sourceRoot(Path)` | `src/main/java` | где искать исходники для подсчёта строк |
| `annotatedWith(...)` | `@Service`, `@Component` | какие классы проверять |
| `classLoader(ClassLoader)` | загрузчик библиотеки | откуда читать классы и baseline |

`sourceRoot` задан относительно рабочего каталога теста. Gradle и Maven запускают тесты из каталога модуля,
поэтому значение по умолчанию подходит для обычной структуры.

### Подключение к legacy-проекту

Чтобы не исправлять всё сразу, сгенерируйте baseline для текущих нарушителей одним прогоном:

```java
System.out.println(ClassSizeRatchet.forPackage("ru.advantum.atms").suggestBaseline());
```

Выведенные строки сохраните в `size-baseline.properties`.

## Ограничения

Строки — косвенная метрика: её можно обойти, вынося код в статические утилиты. Число зависимостей так не
обманешь.

## Сборка

Требования: Java 21+, Maven 3.9.x. Сборочный конфиг: `pom.xml` + `settings.xml`.

```shell
mvn --settings settings.xml clean verify
```

Команда собирает библиотеку, прогоняет тесты, проверяет форматирование (Spotless + palantir-java-format),
формирует отчёт покрытия JaCoCo (`target/site/jacoco/`) и анализирует зависимости (OWASP Dependency-Check).

Форматирование: `mvn --settings settings.xml spotless:apply`.

Пропустить анализ зависимостей при локальной проверке: `-Ddependency-check.skip=true`.
Базу уязвимостей для анализа нужно скачать заранее:

```shell
curl --insecure --silent --output /tmp/dependency-check.tar.gz https://nexus.repo.russianpost.ru/other/repository/idp-raw/tools/owasp-dependency-check/12/dependency-check.tar.gz
mkdir -p /usr/local/dependency-check/
tar xfz /tmp/dependency-check.tar.gz --directory /usr/local/dependency-check/
```
