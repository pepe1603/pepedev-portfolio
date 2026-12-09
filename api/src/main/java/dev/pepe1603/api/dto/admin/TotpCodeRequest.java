package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.NotBlank;

public record TotpCodeRequest(@NotBlank(message = "El código es obligatorio") String code) {
}
