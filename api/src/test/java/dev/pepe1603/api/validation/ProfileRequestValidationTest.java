package dev.pepe1603.api.validation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pepe1603.api.dto.admin.ProfileRequest;
import dev.pepe1603.api.entity.Experience;
import dev.pepe1603.api.entity.Skill;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProfileRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private List<String> invalidPaths(List<Skill> skills, List<Experience> experiences) {
        Map<String, String> text = Map.of("es", "x");
        ProfileRequest request = new ProfileRequest("Pepe", null, text, text, null, null, null, null, null,
                null, null, null, skills, experiences, 0L);
        return validator.validate(request).stream().map(v -> v.getPropertyPath().toString()).toList();
    }

    @Test
    void rechazaUnNombreVisibleDeMasDe60Caracteres() {
        Map<String, String> text = Map.of("es", "x");
        ProfileRequest request = new ProfileRequest("Pepe", "x".repeat(61), text, text, null, null, null, null,
                null, null, null, null, List.of(), List.of(), 0L);
        assertThat(validator.validate(request).stream().map(v -> v.getPropertyPath().toString()).toList())
                .containsExactly("displayName");
    }

    @Test
    void rechazaUnaExperienciaNula() {
        assertThat(invalidPaths(List.of(), Arrays.asList((Experience) null)))
                .containsExactly("experiences[0].<list element>");
    }

    @Test
    void rechazaUnaSkillNula() {
        assertThat(invalidPaths(Arrays.asList((Skill) null), List.of()))
                .containsExactly("skills[0].<list element>");
    }

    @Test
    void rechazaLosCamposVaciosDeUnaExperiencia() {
        assertThat(invalidPaths(List.of(), List.of(new Experience(" ", null, "", null, " ", null))))
                .containsExactlyInAnyOrder("experiences[0].title", "experiences[0].company",
                        "experiences[0].period", "experiences[0].type", "experiences[0].description");
    }

    @Test
    void aceptaUnaExperienciaCompletaSinTraduccion() {
        assertThat(invalidPaths(List.of(), List.of(new Experience("a", "b", "c", "empleo", "d", null))))
                .isEmpty();
    }
}
