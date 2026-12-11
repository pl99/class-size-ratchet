package ru.advantum.classsize.fixture;

import org.springframework.stereotype.Service;

@Service
public class ConstructorInjectedService {
    private final Runnable first;
    private final Runnable second;

    public ConstructorInjectedService(Runnable first, Runnable second) {
        this.first = first;
        this.second = second;
    }

    public void runFirst() {
        first.run();
    }

    public void runSecond() {
        second.run();
    }

    void notPublic() {}

    /** Вложенный класс не считается отдельным бином и не добавляет публичных методов внешнему. */
    public static class Nested {
        public void ignored() {}
    }
}
