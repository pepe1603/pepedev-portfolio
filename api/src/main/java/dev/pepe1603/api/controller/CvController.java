package dev.pepe1603.api.controller;

import dev.pepe1603.api.config.S3Properties;
import dev.pepe1603.api.dto.publicapi.ProfilePublicDTO;
import dev.pepe1603.api.service.PublicCacheService;
import dev.pepe1603.api.service.PublicService;
import dev.pepe1603.api.service.StorageService;
import dev.pepe1603.api.util.LocalizedText;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import java.net.URI;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/public/cv")
public class CvController {

    /** Lo justo para que el navegador siga el 302 y empiece la descarga. */
    private static final int CV_URL_TTL_SECONDS = 300;

    private final PublicService publicService;
    private final PublicCacheService cacheService;
    private final ObjectMapper objectMapper;
    private final MinioClient presignClient;
    private final S3Properties s3Properties;

    public CvController(PublicService publicService, PublicCacheService cacheService, ObjectMapper objectMapper,
                        @Qualifier("presignMinioClient") MinioClient presignClient, S3Properties s3Properties) {
        this.publicService = publicService;
        this.cacheService = cacheService;
        this.objectMapper = objectMapper;
        this.presignClient = presignClient;
        this.s3Properties = s3Properties;
    }

    @GetMapping("/{lang}")
    public ResponseEntity<Void> redirectCv(@PathVariable String lang) {
        String resolved = LocalizedText.normalizeLang(lang);
        String body = cacheService.getProfile(resolved).orElseGet(() -> {
            String fresh = serialize(publicService.getProfile(resolved)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "profile no encontrado")));
            cacheService.putProfile(resolved, fresh);
            return fresh;
        });
        ProfilePublicDTO profile = readProfile(body);
        String cvUrl = pickCvUrl(profile, resolved);
        if (cvUrl == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "CV no disponible");
        }
        // no-store: la URL firmada caduca, un 302 cacheado llevaría a un 403 al rato.
        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Cache-Control", "no-store")
                .location(URI.create(downloadUrl(cvUrl)))
                .build();
    }

    /** Un CV del bucket sale por URL firmada; uno externo (otro hosting) se redirige tal cual. */
    private String downloadUrl(String cvUrl) {
        String name = StorageService.baseName(cvUrl);
        if (name == null) {
            return cvUrl;
        }
        try {
            return presignClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(s3Properties.getPrivateBucket())
                    .object(name)
                    .expiry(CV_URL_TTL_SECONDS)
                    .build());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo firmar la URL del CV", e);
        }
    }

    private String pickCvUrl(ProfilePublicDTO profile, String lang) {
        if ("en".equals(lang)) {
            return profile.cvUrlEn() != null ? profile.cvUrlEn() : profile.cvUrlEs();
        }
        return profile.cvUrlEs() != null ? profile.cvUrlEs() : profile.cvUrlEn();
    }

    private ProfilePublicDTO readProfile(String body) {
        try {
            return objectMapper.readValue(body, ProfilePublicDTO.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("No se pudo deserializar la caché de profile", e);
        }
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("No se pudo serializar la respuesta pública", e);
        }
    }
}