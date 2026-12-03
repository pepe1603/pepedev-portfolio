package dev.pepe1603.api.config;

import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Cliente S3 único para toda la aplicación.
 *
 * <p>El SDK mantiene un pool de conexiones por cliente, así que se crea uno solo y se comparte:
 * uno por servicio abriría un pool HTTP cada uno. Además, todas las llamadas salen por aquí,
 * que es el único punto donde hay que cambiar algo si cambia el almacenamiento. El servidor es Garage (S3); el SDK es el de MinIO, compatible.
 */
@Configuration
public class MinioConfig {

    @Bean
    @Primary
    MinioClient minioClient(S3Properties properties) {
        return MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .region(properties.getRegion())
                .build();
    }

    /**
     * Solo firma URLs, nunca abre conexiones: con la región fijada el SDK no consulta al
     * servidor. Va aparte porque la firma depende del host público, no del interno.
     */
    @Bean
    MinioClient presignMinioClient(S3Properties properties) {
        return MinioClient.builder()
                .endpoint(properties.getPublicEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .region(properties.getRegion())
                .build();
    }
}
