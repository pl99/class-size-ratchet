package ru.advantum.classsize;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Известные нарушители и их зафиксированные размеры. Рост сверх записи и неотражённое уменьшение одинаково
 * считаются нарушением: так улучшения закрепляются, а откат назад невозможен.
 */
final class SizeBaseline {
    private final ClassLimits defaultLimits;
    private final Map<String, ClassLimits> recorded;

    private SizeBaseline(ClassLimits defaultLimits, Map<String, ClassLimits> recorded) {
        this.defaultLimits = defaultLimits;
        this.recorded = recorded;
    }

    static SizeBaseline empty(ClassLimits defaultLimits) {
        return new SizeBaseline(defaultLimits, Map.of());
    }

    static SizeBaseline load(String resource, ClassLoader classLoader, ClassLimits defaultLimits) {
        Properties properties = new Properties();
        try (InputStream stream = classLoader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("Не найден baseline на classpath: " + resource);
            }
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new SizeBaseline(
                defaultLimits,
                properties.stringPropertyNames().stream()
                        .collect(Collectors.toMap(
                                name -> name, name -> ClassLimits.parse(properties.getProperty(name)))));
    }

    Optional<String> check(ClassSize size) {
        ClassLimits limits = recorded.get(size.name());
        return limits == null ? checkNew(size) : checkRecorded(size, limits);
    }

    List<String> staleEntries(Set<String> scannedNames) {
        return recorded.keySet().stream()
                .filter(name -> !scannedNames.contains(name))
                .sorted()
                .toList();
    }

    private Optional<String> checkNew(ClassSize size) {
        List<String> exceeded = exceeded(size, defaultLimits);
        if (exceeded.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(
                size.name() + ": " + String.join(", ", exceeded) + " — вынесите ответственность в отдельный класс");
    }

    private static Optional<String> checkRecorded(ClassSize size, ClassLimits limits) {
        List<String> grown = exceeded(size, limits);
        if (!grown.isEmpty()) {
            return Optional.of(size.name() + " вырос сверх baseline: " + String.join(", ", grown)
                    + " — вынесите ответственность в отдельный класс");
        }
        if (size.lines() < limits.lines()
                || size.dependencies() < limits.dependencies()
                || size.publicMethods() < limits.publicMethods()) {
            return Optional.of(size.name() + " уменьшился — понизьте baseline: " + size.toBaselineEntry());
        }
        return Optional.empty();
    }

    private static List<String> exceeded(ClassSize size, ClassLimits limits) {
        List<String> exceeded = new ArrayList<>();
        compare(exceeded, "строк", size.lines(), limits.lines());
        compare(exceeded, "зависимостей", size.dependencies(), limits.dependencies());
        compare(exceeded, "публичных методов", size.publicMethods(), limits.publicMethods());
        return exceeded;
    }

    private static void compare(List<String> violations, String metric, int actual, int limit) {
        if (actual > limit) {
            violations.add(metric + " " + actual + " > " + limit);
        }
    }
}
