package ru.advantum.classsize;

import java.lang.annotation.Annotation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;

/**
 * «Храповик» размера Spring-бинов. Проверяет классы, прямо помеченные выбранными аннотациями
 * (по умолчанию {@link Service} и {@link Component}): новые — по общим лимитам, известные нарушители — по их
 * записи в baseline.
 *
 * <pre>{@code
 * @Test
 * void serviceClassesDoNotGrow() {
 *     ClassSizeRatchet.forPackage("ru.advantum.atms")
 *             .baseline("size-baseline.properties")
 *             .assertNoViolations();
 * }
 * }</pre>
 */
public final class ClassSizeRatchet {
    private final String basePackage;
    private Path sourceRoot = Path.of("src/main/java");
    private String baselineResource;
    private ClassLimits limits = ClassLimits.DEFAULT;
    private List<Class<? extends Annotation>> annotations = List.of(Service.class, Component.class);
    private ClassLoader classLoader = ClassSizeRatchet.class.getClassLoader();

    private ClassSizeRatchet(String basePackage) {
        this.basePackage = Objects.requireNonNull(basePackage, "basePackage");
    }

    public static ClassSizeRatchet forPackage(String basePackage) {
        return new ClassSizeRatchet(basePackage);
    }

    /** Корень исходников, по которому считаются строки. По умолчанию {@code src/main/java}. */
    public ClassSizeRatchet sourceRoot(Path sourceRoot) {
        this.sourceRoot = Objects.requireNonNull(sourceRoot, "sourceRoot");
        return this;
    }

    /** Ресурс baseline на classpath, например {@code size-baseline.properties}. Без него baseline пуст. */
    public ClassSizeRatchet baseline(String classpathResource) {
        this.baselineResource = Objects.requireNonNull(classpathResource, "classpathResource");
        return this;
    }

    /** Лимиты для классов, которых нет в baseline. По умолчанию {@link ClassLimits#DEFAULT}. */
    public ClassSizeRatchet limits(ClassLimits limits) {
        this.limits = Objects.requireNonNull(limits, "limits");
        return this;
    }

    /** Аннотации проверяемых классов. Мета-аннотации не учитываются: {@code @RestController} не попадёт под {@code @Component}. */
    @SafeVarargs
    public final ClassSizeRatchet annotatedWith(Class<? extends Annotation>... annotations) {
        this.annotations = List.of(annotations);
        return this;
    }

    public ClassSizeRatchet classLoader(ClassLoader classLoader) {
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader");
        return this;
    }

    /** Размеры всех проверяемых классов, у которых есть исходник в {@link #sourceRoot(Path)}. */
    public List<ClassSize> measure() {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        annotations.forEach(annotation -> scanner.addIncludeFilter(new AnnotationTypeFilter(annotation, false)));
        // На classpath теста лежат и тестовые бины; учитываем только классы с исходником в sourceRoot.
        return scanner.findCandidateComponents(basePackage).stream()
                .map(definition -> ClassUtils.resolveClassName(definition.getBeanClassName(), classLoader))
                .filter(type -> Files.isRegularFile(ClassSize.sourceFile(type, sourceRoot)))
                .map(type -> ClassSize.measure(type, sourceRoot))
                .toList();
    }

    /** Все нарушения: превышение лимитов, рост или уменьшение относительно baseline, устаревшие записи. */
    public List<String> violations() {
        List<ClassSize> classes = measure();
        if (classes.isEmpty()) {
            return List.of("Не найдено ни одного класса в " + basePackage + " с исходником в "
                    + sourceRoot.toAbsolutePath() + " — проверьте пакет и sourceRoot");
        }
        SizeBaseline baseline = loadBaseline();
        List<String> violations = new ArrayList<>(
                classes.stream().map(baseline::check).flatMap(Optional::stream).toList());
        Set<String> names = classes.stream().map(ClassSize::name).collect(Collectors.toSet());
        baseline.staleEntries(names)
                .forEach(name -> violations.add(name + " нет среди проверяемых классов — удалите запись из baseline"));
        return violations;
    }

    public void assertNoViolations() {
        List<String> violations = violations();
        if (!violations.isEmpty()) {
            throw new AssertionError("Нарушены лимиты размера классов:\n  " + String.join("\n  ", violations));
        }
    }

    /** Содержимое baseline для текущих нарушителей лимитов: помогает подключить проверку к legacy-проекту. */
    public String suggestBaseline() {
        return measure().stream()
                .filter(size -> size.lines() > limits.lines()
                        || size.dependencies() > limits.dependencies()
                        || size.publicMethods() > limits.publicMethods())
                .map(ClassSize::toBaselineEntry)
                .sorted()
                .collect(Collectors.joining("\n"));
    }

    private SizeBaseline loadBaseline() {
        return baselineResource == null
                ? SizeBaseline.empty(limits)
                : SizeBaseline.load(baselineResource, classLoader, limits);
    }
}
