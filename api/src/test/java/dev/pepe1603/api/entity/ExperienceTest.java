package dev.pepe1603.api.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ExperienceTest {

    private final Experience experience = new Experience("Desarrollador", "Proyecto", "2025 - Actualidad",
            "proyecto", "Descripción", Map.of("title", "Developer", "period", "2025 - Present", "description", " "));

    @Test
    void enInglesUsaLaTraduccionYCaeAlEspanolSiFalta() {
        assertThat(experience.localized("en"))
                .isEqualTo(new Experience("Developer", "Proyecto", "2025 - Present", "proyecto", "Descripción", null));
    }

    @Test
    void enEspanolIgnoraLaTraduccion() {
        assertThat(experience.localized("es"))
                .isEqualTo(new Experience("Desarrollador", "Proyecto", "2025 - Actualidad", "proyecto", "Descripción", null));
    }

    @Test
    void sinTraduccionDevuelveElEspanol() {
        Experience sola = new Experience("Desarrollador", "Proyecto", "2025", "proyecto", "Descripción", null);
        assertThat(sola.localized("en")).isEqualTo(sola);
    }
}
