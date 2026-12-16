package dev.pepe1603.api.entity;

import java.util.Map;

/** Los campos sueltos van en español; {@code en} es opcional y puede traer solo algunos. */
public record Experience(String title, String company, String period, String type, String description,
        Map<String, String> en) {

    public Experience localized(String lang) {
        if (!"en".equals(lang) || en == null) {
            return new Experience(title, company, period, type, description, null);
        }
        return new Experience(pick("title", title), pick("company", company), pick("period", period),
                type, pick("description", description), null);
    }

    private String pick(String key, String fallback) {
        String value = en.get(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}
