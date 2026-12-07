package dev.pepe1603.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.OtpChallengeStore;
import dev.pepe1603.api.security.OtpChallengeStore.OtpChallenge;
import dev.pepe1603.api.security.OtpProperties;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TotpServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final OtpChallengeStore store = mock(OtpChallengeStore.class);
    private final OtpProperties props = mock(OtpProperties.class);
    private final TotpService service = new TotpService(users, store, props, "clave-de-prueba");

    private static long currentStep() {
        return System.currentTimeMillis() / 1000 / 30;
    }

    @Test
    void vectorRfc6238() {
        byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        assertThat(TotpService.totp(secret, 59 / 30)).isEqualTo("287082");
        assertThat(TotpService.base32(secret)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
    }

    @Test
    void altaConfirmacionReplayYRecuperacion() {
        User user = new User();
        user.setEmail("a@b.es");
        String base32 = service.startSetup(user);
        byte[] secret = fromBase32(base32);

        String code = TotpService.totp(secret, currentStep());
        assertThat(service.confirmSetup(user, "000000")).isEmpty();
        Optional<List<String>> codes = service.confirmSetup(user, code);
        assertThat(codes).isPresent();
        assertThat(codes.get()).hasSize(10);
        assertThat(user.getTotpEnabled()).isTrue();

        // El mismo código no vale dos veces (ni en login).
        given(store.peek("c1")).willReturn(Optional.of(new OtpChallenge("a@b.es", TotpService.CHALLENGE_MARK)));
        given(users.findByEmail("a@b.es")).willReturn(Optional.of(user));
        assertThat(service.verifyLogin("c1", code)).isEmpty();

        // Un código de recuperación vale una vez.
        String recovery = codes.get().get(0);
        assertThat(service.verifyLogin("c1", recovery)).isPresent();
        assertThat(service.verifyLogin("c1", recovery)).isEmpty();
        assertThat(service.recoveryCodesLeft(user)).isEqualTo(9);
    }

    @Test
    void unChallengeDeEmailNoSeResuelveConTotp() {
        given(store.peek("c2")).willReturn(Optional.of(new OtpChallenge("a@b.es", "a".repeat(64))));
        assertThat(service.isTotpChallenge("c2")).isFalse();
        assertThat(service.verifyLogin("c2", "123456")).isEmpty();
    }

    private static byte[] fromBase32(String s) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : s.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
