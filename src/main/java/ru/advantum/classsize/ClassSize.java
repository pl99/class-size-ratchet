package ru.advantum.classsize;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;

/** Измеренный размер класса. */
public record ClassSize(String name, int lines, int dependencies, int publicMethods) {

    static ClassSize measure(Class<?> type, Path sourceRoot) {
        return new ClassSize(
                type.getName(), lines(sourceFile(type, sourceRoot)), dependencies(type), publicMethods(type));
    }

    /** Исходник верхнеуровневого класса: у вложенных классов строки считаются по файлу внешнего. */
    static Path sourceFile(Class<?> type, Path sourceRoot) {
        String topLevel = type.getName().replaceFirst("\\$.*", "");
        return sourceRoot.resolve(topLevel.replace('.', '/') + ".java");
    }

    /** Запись для baseline: {@code имя=строки,зависимости,публичные методы}. */
    public String toBaselineEntry() {
        return name + "=" + lines + "," + dependencies + "," + publicMethods;
    }

    private static int lines(Path source) {
        try (Stream<String> lines = Files.lines(source, StandardCharsets.UTF_8)) {
            return (int) lines.count();
        } catch (IOException e) {
            throw new UncheckedIOException("Нет исходника " + source.toAbsolutePath(), e);
        }
    }

    /** Параметры самого длинного конструктора плюс поля и методы с {@link Autowired}. */
    private static int dependencies(Class<?> type) {
        int constructorDependencies = Arrays.stream(type.getDeclaredConstructors())
                .mapToInt(Constructor::getParameterCount)
                .max()
                .orElse(0);
        long fieldDependencies = Arrays.stream(type.getDeclaredFields())
                .filter(ClassSize::isAutowired)
                .count();
        long methodDependencies = Arrays.stream(type.getDeclaredMethods())
                .filter(ClassSize::isAutowired)
                .count();
        return constructorDependencies + (int) fieldDependencies + (int) methodDependencies;
    }

    private static boolean isAutowired(AnnotatedElement element) {
        return element.isAnnotationPresent(Autowired.class);
    }

    private static int publicMethods(Class<?> type) {
        return (int) Arrays.stream(type.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> !method.isSynthetic() && !method.isBridge())
                .map(Method::getName)
                .count();
    }
}
