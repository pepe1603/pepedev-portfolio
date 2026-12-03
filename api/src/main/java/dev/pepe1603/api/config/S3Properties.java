package dev.pepe1603.api.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Datos de conexión al bucket S3 que sustituye al directorio local de subidas.
 *
 * <p>Hoy el endpoint apunta a un MinIO en {@code localhost}; dentro de poco será el mismo
 * MinIO en Docker en la red del monorepo, y por eso <b>solo</b> hay un endpoint: cambiar de
 * máquina es cambiar {@code APP_S3_ENDPOINT}, no tocar código ni rehacer migraciones.
 *
 * <p>Las credenciales no tienen valor por defecto a propósito: si faltan, la aplicación debe
 * morir al arrancar con un error claro en vez de subir ficheros a un bucket con la clave de otro.
 * El resto sí lleva default porque no son secretos y los del MinIO de local son conocidos.
 */
@Getter
@Component
public class S3Properties {

    @Value("${APP_S3_ENDPOINT:http://localhost:9000}")
    private String endpoint;

    @Value("${APP_S3_ACCESS_KEY}")
    private String accessKey;

    @Value("${APP_S3_SECRET_KEY}")
    private String secretKey;

    @Value("${APP_S3_BUCKET:portfolio}")
    private String bucket;

    /**
     * Bucket sin acceso web para lo que no debe ser público (hoy, el CV). Solo se lee con URLs
     * firmadas de vida corta. El default va también en el campo para los tests que montan la
     * clase con {@code new}.
     */
    @Value("${APP_S3_PRIVATE_BUCKET:portfolio-private}")
    private String privateBucket = "portfolio-private";

    /**
     * Host con el que se firman las URLs presigned. La firma incluye el host, así que tiene que
     * ser el que ve el navegador (en producción {@code https://s3.<dominio>}, el proxy hacia
     * garage:3900), no el {@code garage:3900} de la red interna.
     */
    @Value("${APP_S3_PUBLIC_ENDPOINT:${APP_S3_ENDPOINT:http://localhost:9000}}")
    private String publicEndpoint;

    /**
     * S3 no tiene regiones de verdad, pero el protocolo las exige en la firma. MinIO acepta
     * cualquiera; se pone una explícita para no depender del default del SDK.
     */
    @Value("${APP_S3_REGION:us-east-1}")
    private String region;
}