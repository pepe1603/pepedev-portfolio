package dev.pepe1603.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.pepe1603.api.config.S3Properties;
import dev.pepe1603.api.service.PublicCacheService;
import dev.pepe1603.api.service.PublicService;
import io.minio.MinioClient;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class CvControllerTest {

    private static final String CV = "123e4567-e89b-12d3-a456-426614174000.pdf";

    private PublicCacheService cache;
    private CvController controller;

    @BeforeEach
    void setUp() {
        cache = mock(PublicCacheService.class);
        S3Properties s3 = new S3Properties();
        ReflectionTestUtils.setField(s3, "region", "garage");
        // Cliente real: firmar es cálculo local, no abre conexiones con la región fijada.
        MinioClient presign = MinioClient.builder()
                .endpoint("https://s3.example.dev")
                .credentials("GKtest", "secret")
                .region("garage")
                .build();
        controller = new CvController(mock(PublicService.class), cache, JsonMapper.builder().build(), presign, s3);
    }

    private void profileWithCv(String cvUrl) {
        when(cache.getProfile("es")).thenReturn(Optional.of("{\"cvUrlEs\":\"" + cvUrl + "\"}"));
    }

    @Test
    void elCvDelBucketSaleConUrlFirmadaDeCortaVidaDelHostPublico() {
        profileWithCv("http://localhost:8080/files/" + CV);

        ResponseEntity<Void> response = controller.redirectCv("es");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        String location = response.getHeaders().getLocation().toString();
        assertThat(location).startsWith("https://s3.example.dev/portfolio-private/" + CV + "?");
        assertThat(location).contains("X-Amz-Expires=300").contains("X-Amz-Signature=");
    }

    @Test
    void unCvExternoSeRedirigeTalCual() {
        profileWithCv("https://otro-hosting.example/cv.pdf");

        ResponseEntity<Void> response = controller.redirectCv("es");

        assertThat(response.getHeaders().getLocation().toString()).isEqualTo("https://otro-hosting.example/cv.pdf");
    }
}
