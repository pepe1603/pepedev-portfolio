package dev.pepe1603.api.entity;

import dev.pepe1603.api.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 320, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "token_version", nullable = false)
    private Integer tokenVersion = 0;

    @Column(name = "otp_enabled", nullable = false)
    private Boolean otpEnabled = Boolean.FALSE;

    /** Secreto TOTP cifrado (AES-GCM, base64). Con totp_enabled=false es un alta a medio confirmar. */
    @Column(name = "totp_secret")
    private String totpSecret;

    @Column(name = "totp_enabled", nullable = false)
    private Boolean totpEnabled = Boolean.FALSE;

    /** Último intervalo de 30 s aceptado: un código ya usado no vale dos veces. */
    @Column(name = "totp_last_step", nullable = false)
    private Long totpLastStep = 0L;

    /** Hashes SHA-256 de los códigos de recuperación que quedan, separados por coma. */
    @Column(name = "totp_recovery_hashes")
    private String totpRecoveryHashes;
}
