package ru.advantum.classsize;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.stereotype.Service;
import ru.advantum.classsize.fixture.ConstructorInjectedService;
import ru.advantum.classsize.fixture.FieldInjectedComponent;

class ClassSizeRatchetTest {
    private static final String FIXTURES = "ru.advantum.classsize.fixture";
    private static final Path TEST_SOURCES = Path.of("src/test/java");
    private static final String SERVICE = ConstructorInjectedService.class.getName();
    private static final String COMPONENT = FieldInjectedComponent.class.getName();
    private static final ClassLimits TIGHT = new ClassLimits(1, 0, 0);

    @TempDir
    Path baselineDir;

    @Test
    void measuresOnlyAnnotatedClassesWithSources() throws IOException {
        Map<String, ClassSize> sizes = sizesByName(ratchet());

        assertThat(sizes).containsOnlyKeys(SERVICE, COMPONENT);
        assertThat(sizes.get(SERVICE)).isEqualTo(new ClassSize(SERVICE, lines(ConstructorInjectedService.class), 2, 2));
        assertThat(sizes.get(COMPONENT)).isEqualTo(new ClassSize(COMPONENT, lines(FieldInjectedComponent.class), 3, 1));
    }

    @Test
    void passesWithinDefaultLimits() {
        ratchet().assertNoViolations();
    }

    @Test
    void reportsNewClassOverLimits() {
        assertThat(ratchet().limits(TIGHT).violations())
                .anySatisfy(violation -> assertThat(violation)
                        .startsWith(SERVICE + ": ")
                        .contains("зависимостей 2 > 0", "публичных методов 2 > 0")
                        .endsWith("вынесите ответственность в отдельный класс"));
    }

    @Test
    void recordedClassMatchingBaselinePasses() throws IOException {
        withBaseline(TIGHT, entry(SERVICE, 0, 0, 0), entry(COMPONENT, 0, 0, 0)).assertNoViolations();
    }

    @Test
    void reportsGrowthOverBaseline() throws IOException {
        assertThat(withBaseline(TIGHT, entry(SERVICE, 0, -1, 0), entry(COMPONENT, 0, 0, 0))
                        .violations())
                .containsExactly(SERVICE
                        + " вырос сверх baseline: зависимостей 2 > 1 — вынесите ответственность в отдельный класс");
    }

    @Test
    void reportsShrinkWithNewBaselineEntry() throws IOException {
        ClassSize service = sizesByName(ratchet()).get(SERVICE);

        assertThat(withBaseline(TIGHT, entry(SERVICE, 5, 0, 0), entry(COMPONENT, 0, 0, 0))
                        .violations())
                .containsExactly(SERVICE + " уменьшился — понизьте baseline: " + service.toBaselineEntry());
    }

    @Test
    void reportsStaleEntries() throws IOException {
        assertThat(withBaseline(ClassLimits.DEFAULT, "com.example.Gone=1,1,1").violations())
                .containsExactly("com.example.Gone нет среди проверяемых классов — удалите запись из baseline");
    }

    @Test
    void assertionListsEveryViolation() {
        assertThatThrownBy(() -> ratchet().limits(TIGHT).assertNoViolations())
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(SERVICE)
                .hasMessageContaining(COMPONENT);
    }

    @Test
    void failsWhenNothingIsScanned() {
        assertThat(ClassSizeRatchet.forPackage("com.example.missing")
                        .sourceRoot(TEST_SOURCES)
                        .violations())
                .singleElement()
                .asString()
                .startsWith("Не найдено ни одного класса в com.example.missing");
    }

    @Test
    void restrictsCheckToGivenAnnotations() {
        assertThat(sizesByName(ratchet().annotatedWith(Service.class))).containsOnlyKeys(SERVICE);
    }

    @Test
    void suggestsBaselineForCurrentViolators() {
        List<ClassSize> sizes = ratchet().measure();

        assertThat(ratchet().limits(TIGHT).suggestBaseline())
                .isEqualTo(
                        sizes.stream().map(ClassSize::toBaselineEntry).sorted().collect(Collectors.joining("\n")));
        assertThat(ratchet().suggestBaseline()).isEmpty();
    }

    @Test
    void rejectsMalformedBaselineEntry() throws IOException {
        ClassSizeRatchet ratchet = withBaseline(ClassLimits.DEFAULT, SERVICE + "=1,2");

        assertThatThrownBy(ratchet::violations)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1,2");
    }

    @Test
    void failsOnMissingBaselineResource() {
        assertThatThrownBy(() -> ratchet().baseline("missing.properties").violations())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing.properties");
    }

    private static ClassSizeRatchet ratchet() {
        return ClassSizeRatchet.forPackage(FIXTURES).sourceRoot(TEST_SOURCES);
    }

    /** Baseline из реальных размеров со сдвигом: так тест не зависит от форматирования образцов. */
    private String entry(String name, int linesDelta, int dependenciesDelta, int publicMethodsDelta) {
        ClassSize size = sizesByName(ratchet()).get(name);
        return name + "=" + (size.lines() + linesDelta) + "," + (size.dependencies() + dependenciesDelta) + ","
                + (size.publicMethods() + publicMethodsDelta);
    }

    private ClassSizeRatchet withBaseline(ClassLimits limits, String... entries) throws IOException {
        Files.writeString(
                baselineDir.resolve("baseline.properties"), String.join("\n", entries), StandardCharsets.UTF_8);
        ClassLoader loader = new URLClassLoader(
                new URL[] {baselineDir.toUri().toURL()}, getClass().getClassLoader());
        return ratchet().limits(limits).classLoader(loader).baseline("baseline.properties");
    }

    private static Map<String, ClassSize> sizesByName(ClassSizeRatchet ratchet) {
        return ratchet.measure().stream().collect(Collectors.toMap(ClassSize::name, size -> size));
    }

    private static int lines(Class<?> type) throws IOException {
        try (Stream<String> lines = Files.lines(ClassSize.sourceFile(type, TEST_SOURCES))) {
            return (int) lines.count();
        }
    }
}
