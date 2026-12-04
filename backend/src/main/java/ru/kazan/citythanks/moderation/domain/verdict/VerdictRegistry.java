package ru.kazan.citythanks.moderation.domain.verdict;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class VerdictRegistry {

    private final List<VerdictDefinition> definitions;
    private final Map<String, VerdictDefinition> definitionsByCode;

    public VerdictRegistry(List<VerdictDefinition> definitions) {
        Objects.requireNonNull(definitions, "definitions");
        if (definitions.isEmpty()) {
            throw new IllegalArgumentException("Реестр вердиктов не должен быть пустым");
        }

        Map<String, VerdictDefinition> byCode = new LinkedHashMap<>();
        for (VerdictDefinition definition : definitions) {
            Objects.requireNonNull(definition, "definition");
            if (byCode.putIfAbsent(definition.code(), definition) != null) {
                throw new IllegalArgumentException("Дублирующийся код вердикта: " + definition.code());
            }
        }
        if (byCode.values().stream().noneMatch(VerdictDefinition::needsModeratorAttention)) {
            throw new IllegalArgumentException("В реестре нужен хотя бы один вердикт с needsModeratorAttention");
        }

        this.definitions = List.copyOf(definitions);
        this.definitionsByCode = Map.copyOf(byCode);
    }

    public List<VerdictDefinition> definitions() {
        return definitions;
    }

    public Optional<VerdictDefinition> find(String code) {
        return Optional.ofNullable(definitionsByCode.get(code));
    }

    public boolean contains(String code) {
        return definitionsByCode.containsKey(code);
    }

    public VerdictDefinition require(String code) {
        return find(code)
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный вердикт: " + code));
    }

    /**
     * Вердикт для случаев, когда ответ агента невозможно использовать (fallback в ручную проверку).
     */
    public VerdictDefinition fallbackDefinition() {
        return definitions.stream()
                .filter(VerdictDefinition::needsModeratorAttention)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Нет вердикта для ручной проверки"));
    }

    /**
     * Вердикт для блокировки без публикации и без ручной проверки (например, провал скриптов).
     */
    public VerdictDefinition rejectionDefinition() {
        return definitions.stream()
                .filter(definition -> !definition.publishes() && !definition.needsModeratorAttention())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Нет блокирующего вердикта"));
    }
}
