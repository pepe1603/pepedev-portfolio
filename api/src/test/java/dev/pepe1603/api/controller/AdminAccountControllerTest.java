package dev.pepe1603.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.pepe1603.api.dto.admin.EmailChangeConfirm;
import dev.pepe1603.api.dto.admin.PasswordChangeRequest;
import dev.pepe1603.api.entity.AuthSession;
import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.repository.AuthSessionRepository;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.AccessTokenReader;
import dev.pepe1603.api.security.LoginRateLimiter;
import dev.pepe1603.api.security.PasswordConfirmation;
import dev.pepe1603.api.security.TokenBlacklist;
import dev.pepe1603.api.service.AuditService;
import dev.pepe1603.api.service.MailService;
import dev.pepe1603.api.service.OtpService;
import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AdminAccountControllerTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final AccessTokenReader tokenReader = mock(AccessTokenReader.class);
    private final OtpService otpService = mock(OtpService.class);
    private final LoginRateLimiter limiter = mock(LoginRateLimiter.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AdminAccountController controller = new AdminAccountController(userRepository, sessions,
            tokenReader, mock(TokenBlacklist.class), encoder, new PasswordConfirmation(encoder, limiter), otpService, mock(MailService.class),
            mock(AuditService.class));

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final UUID currentSid = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("admin@test.es");
        user.setPasswordHash(encoder.encode("clave-actual"));
        Claims claims = mock(Claims.class);
        given(claims.getSubject()).willReturn("admin@test.es");
        given(claims.get("sid", String.class)).willReturn(currentSid.toString());
        given(tokenReader.read(any())).willReturn(Optional.of(claims));
        given(userRepository.findByEmail("admin@test.es")).willReturn(Optional.of(user));
    }

    private AuthSession session(UUID id) {
        AuthSession session = new AuthSession();
        session.setSessionId(id);
        session.setRefreshJti("jti-" + id);
        session.setExpiresAt(Instant.now().plusSeconds(3600));
        return session;
    }

    @Test
    void contrasenaActualIncorrectaDa400YNoGuarda() {
        assertThatThrownBy(() -> controller.changePassword(
                new PasswordChangeRequest("otra", "nueva-clave-1"), request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(userRepository, never()).save(any());
    }

    @Test
    void cambiarContrasenaCierraLasOtrasSesionesYMantieneLaActual() {
        AuthSession actual = session(currentSid);
        AuthSession otra = session(UUID.randomUUID());
        given(sessions.findAllByUserIdAndRevokedAtIsNullOrderByLastSeenAtDesc(user.getId()))
                .willReturn(List.of(actual, otra));

        controller.changePassword(new PasswordChangeRequest("clave-actual", "nueva-clave-1"), request);

        assertThat(encoder.matches("nueva-clave-1", user.getPasswordHash())).isTrue();
        assertThat(otra.getRevokedAt()).isNotNull();
        assertThat(actual.getRevokedAt()).isNull();
    }

    @Test
    void confirmarConCodigoInvalidoDa400YNoCambiaElEmail() {
        given(otpService.consume("c1", "000000")).willReturn(Optional.empty());

        assertThatThrownBy(() -> controller.confirmEmailChange(new EmailChangeConfirm("c1", "000000"), request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(user.getEmail()).isEqualTo("admin@test.es");
    }

    @Test
    void confirmarEmailLoCambiaYCierraTodasLasSesiones() {
        AuthSession actual = session(currentSid);
        given(otpService.consume("c1", "123456")).willReturn(Optional.of("nuevo@test.es"));
        given(userRepository.findByEmail("nuevo@test.es")).willReturn(Optional.empty());
        given(sessions.findAllByUserIdAndRevokedAtIsNullOrderByLastSeenAtDesc(user.getId()))
                .willReturn(List.of(actual));

        controller.confirmEmailChange(new EmailChangeConfirm("c1", "123456"), request);

        assertThat(user.getEmail()).isEqualTo("nuevo@test.es");
        assertThat(user.getTokenVersion()).isEqualTo(1);
        assertThat(actual.getRevokedAt()).isNotNull();
    }
}
