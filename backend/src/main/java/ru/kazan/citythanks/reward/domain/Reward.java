package ru.kazan.citythanks.reward.domain;

import java.util.Objects;

/**
 * Награда каталога. stock уменьшается при обмене.
 */
public record Reward(
        String id,
        String title,
        RewardType type,
        int cost,
        int stock,
        String description
) {

    public Reward {
        requireText(id, "id");
        requireText(title, "title");
        Objects.requireNonNull(type, "type");
        if (cost <= 0) {
            throw new IllegalArgumentException("cost должен быть положительным");
        }
        if (stock < 0) {
            throw new IllegalArgumentException("stock не может быть отрицательным");
        }
    }

    public Reward withStock(int newStock) {
        return new Reward(id, title, type, cost, newStock, description);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
