package dev.pepe1603.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.pepe1603.api.dto.admin.ProfileRequest;
import dev.pepe1603.api.entity.Profile;
import dev.pepe1603.api.enums.AuditAction;
import dev.pepe1603.api.enums.AuditResource;
import dev.pepe1603.api.repository.ProfileRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AdminProfileServiceTest {

    private final ProfileRepository profileRepository = mock(ProfileRepository.class);
    private final PublicCacheService cacheService = mock(PublicCacheService.class);
    private final OrphanFileCleaner orphanFileCleaner = mock(OrphanFileCleaner.class);
    private final AuditService auditService = mock(AuditService.class);
    private final AdminProfileService service =
            new AdminProfileService(profileRepository, cacheService, orphanFileCleaner, auditService);

    @Test
    void updateLimpiaLosCvAntiguosPeroNuncaElAvatar() {
        Profile profile = new Profile();
        profile.setVersion(0L);
        // Avatar y CV del estado anterior; el update los reemplaza. El avatar
        // viejo NO debe borrarse (puede querer reutilizarse), los CV sí —el
        // cleaner decide si de verdad nadie los usa—.
        profile.setAvatarUrl("/files/123e4567-e89b-12d3-a456-426614174000.png");
        profile.setCvUrlEs("/files/123e4567-e89b-12d3-a456-426614174001.pdf");
        profile.setCvUrlEn("/files/123e4567-e89b-12d3-a456-426614174002.pdf");
        given(profileRepository.findById((short) 1)).willReturn(Optional.of(profile));
        given(profileRepository.saveAndFlush(any(Profile.class))).willAnswer(inv -> inv.getArgument(0));

        ProfileRequest request = new ProfileRequest(
                "Pepe Dev",
                null,
                Map.of("es", "Desarrollador"),
                Map.of("es", "Bio"),
                null, null, null, null, null, null, null,
                "/files/123e4567-e89b-12d3-a456-426614174003.png",
                List.of(), List.of(), 0L);

        service.update(request);

        verify(orphanFileCleaner).cleanupIfUnreferenced("/files/123e4567-e89b-12d3-a456-426614174001.pdf");
        verify(orphanFileCleaner).cleanupIfUnreferenced("/files/123e4567-e89b-12d3-a456-426614174002.pdf");
        verify(orphanFileCleaner, never()).cleanupIfUnreferenced("/files/123e4567-e89b-12d3-a456-426614174000.png");
        verify(cacheService).evictProfile();
        verify(auditService).record(AuditAction.UPDATE, AuditResource.PROFILE, null, "perfil actualizado");
    }

    @Test
    void updateConUnaVersionViejaDa409YNoTocaNada() {
        Profile profile = new Profile();
        profile.setVersion(2L);
        profile.setCvUrlEs("/files/nuevo.pdf");
        given(profileRepository.findById((short) 1)).willReturn(Optional.of(profile));

        ProfileRequest stale = new ProfileRequest(
                "Pepe Dev", null, Map.of("es", "x"), Map.of("es", "x"),
                null, null, null, null, null, "/files/viejo.pdf", null, null,
                List.of(), List.of(), 1L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.update(stale));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("/files/nuevo.pdf", profile.getCvUrlEs());
        verifyNoInteractions(orphanFileCleaner, cacheService, auditService);
    }

    private Profile updateConNombreVisible(String displayName) {
        Profile profile = new Profile();
        profile.setVersion(0L);
        profile.setDisplayName("Anterior");
        given(profileRepository.findById((short) 1)).willReturn(Optional.of(profile));
        given(profileRepository.saveAndFlush(any(Profile.class))).willAnswer(inv -> inv.getArgument(0));

        service.update(new ProfileRequest(
                "José Colombio González", displayName, Map.of("es", "x"), Map.of("es", "x"),
                null, null, null, null, null, null, null, null,
                List.of(), List.of(), 0L));
        return profile;
    }

    @Test
    void updateRecortaElNombreVisible() {
        assertEquals("José González", updateConNombreVisible("  José González  ").getDisplayName());
    }

    @Test
    void updateGuardaNullSiElNombreVisibleLlegaVacio() {
        assertNull(updateConNombreVisible("   ").getDisplayName());
        assertNull(updateConNombreVisible(null).getDisplayName());
    }
}
