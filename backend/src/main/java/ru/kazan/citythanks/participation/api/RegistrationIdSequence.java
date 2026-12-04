package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Общий генератор идентификаторов записей для предрегистрации и walk-in.
 */
@Component
public class RegistrationIdSequence {

    private final AtomicLong sequence = new AtomicLong();

    public String next() {
        return "reg-" + sequence.incrementAndGet();
    }
}
