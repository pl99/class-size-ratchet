package ru.advantum.classsize.fixture;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class FieldInjectedComponent {
    @Autowired
    private Runnable first;

    @Autowired
    private Runnable second;

    private Runnable notInjected;

    @Autowired
    void setThird(Runnable third) {
        this.notInjected = third;
    }

    public void run() {
        first.run();
        second.run();
        notInjected.run();
    }
}
