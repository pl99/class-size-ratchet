package ru.advantum.classsize;

/** Предельные значения метрик класса: строки исходника, внедряемые зависимости, публичные методы. */
public record ClassLimits(int lines, int dependencies, int publicMethods) {

    /** Лимиты по умолчанию для классов, которых нет в baseline. */
    public static final ClassLimits DEFAULT = new ClassLimits(600, 10, 25);

    /** Разбирает запись baseline вида {@code строки,зависимости,публичные методы}. */
    static ClassLimits parse(String value) {
        String[] parts = value.split(",");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Ожидается «строки,зависимости,публичные методы»: " + value);
        }
        return new ClassLimits(
                Integer.parseInt(parts[0].trim()),
                Integer.parseInt(parts[1].trim()),
                Integer.parseInt(parts[2].trim()));
    }
}
