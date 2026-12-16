package dev.pepe1603.api.entity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** Los campos sueltos van en español; {@code en} es opcional y puede traer solo algunos. */
public record Experience(
        @NotBlank(message = "El título es obligatorio") String title,
        @NotBlank(message = "La empresa o el contexto es obligatorio") String company,
        @NotBlank(message = "El periodo es obligatorio") String period,
        @NotNull(message = "El tipo es obligatorio") String type,
        @NotBlank(message = "La descripción es obligatoria") String description,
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
