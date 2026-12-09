package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.NotBlank;

public record PasswordOnlyRequest(@NotBlank(message = "La contraseña actual es obligatoria") String currentPassword) {
}
