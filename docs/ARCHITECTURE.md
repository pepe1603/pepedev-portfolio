# Arquitectura e infraestructura — pepedev-portfolio

> Última actualización: 2026-12-02 · Describe el estado vigente: todo corre en Docker
> (`docker-compose.yml` + `docker-compose.prod.yml`).

## 1. Visión general

**Producción (VPS)** — todo-en-uno con Docker Compose detrás del Caddy central del VPS (contenedor aparte, TLS automático):

```
                  Internet · HTTPS (dominio)
                            │
          ┌─────────────────▼──────────────────┐
          │  Caddy central :80/:443            │
          │   ├─ <dominio>        → portfolio-web    :3000│
          │   ├─ api.<dominio>    → portfolio-api    :8080│
          │   ├─ files.<dominio>  → portfolio-garage :3902│  (lectura anónima, bucket público)
          │   └─ s3.<dominio>     → portfolio-garage :3900│  (solo GET/HEAD firmados: CV)
          │                                    │
          │  api ──▶ PostgreSQL · Redis · Garage│  (red interna, sin puertos públicos)
          └────────────────────────────────────┘
```

**Desarrollo**: `docker compose up -d --build` levanta todo en local (Postgres :5432,
Redis :6379, Garage :3900, API :8080, web :3000). También se puede ejecutar `api` y `web`
en el host (`./mvnw spring-boot:run`, `pnpm dev`) apuntando a esos servicios del compose.

Principios:

- **Configuración por entorno**: URLs, API keys y secretos solo por variables de entorno
  (plantilla en `.env.example`).
- **Misma imagen en dev y prod**: la producción solo cierra los puertos y une web, api
  y garage a la red externa `web` del Caddy central (`docker-compose.prod.yml`). Detalle operativo en [PRODUCCION.md](PRODUCCION.md).


## 2. Decisiones tecnológicas

| Decisión | Elección | Justificación |
|---|---|---|
| Backend | **Spring Boot 4.1 · Java 21 · Maven** | Ya domino Spring (JWT, Hibernate): entrega rápida y el portafolio demuestra mi skill más fuerte ante reclutadores. *NestJS descartado*: curva de aprendizaje innecesaria retrasaría la entrega. *Express descartado*: sin estructura suficiente para un CRM. |
| ORM | JPA / Hibernate | Conocimiento previo directo; equivalente natural en Java |
| Migraciones | Flyway | Versionado de schema reproducible en dev y prod |
| Seguridad | Spring Security + jjwt + BCrypt | Patrón que ya manejo; filtros por endpoint |
| Docs API | springdoc-openapi (Swagger UI) | El contrato OpenAPI es la fuente para consumir desde Nuxt |
| Frontend | Nuxt 4 + Nuxt UI + Tailwind CSS v4 | SSR/SSG → SEO obligatorio para portafolio; i18n integrado |
| DB | PostgreSQL | Relacional, encaja con el modelo |
| Caché | Redis | Rate limiting, caché de listados, refresh tokens revocados |
| Almacenamiento | **Garage (S3) con dos buckets** | Público (imágenes): en dev lo sirve la API como proxy en `/files/**`; en prod se lee anónimo por `files.<dominio>`. Privado (CV): solo URLs firmadas de 5 min. La URL pública guardada en la BD es contrato: cambiarla obliga a migrar. Detalle y alternativas descartadas en [STORAGE.md](STORAGE.md) |
| Correo | **JavaMailSender + `ThreadPoolExecutor` propio, sin broker** | Best-effort: un SMTP caído nunca tumba una petición, así que el envío sale de la petición a un hilo dedicado con cola acotada. Sin RabbitMQ, reintentos ni outbox: a esta escala el correo perdido se recupera con un reenvío. Detalle y alternativas descartadas en [CORREO.md](CORREO.md) |
| Modelo de datos | **Mínimo: 8 tablas + JSONB** (5 de dominio y 3 de soporte) | Un solo dueño y volumen pequeño; lista de presentación embebida, tabla solo si hay página/filtro propio. Detalle en [MODELO-DATOS.md](MODELO-DATOS.md) |

Nota: al ser Java ↔ TypeScript no se comparten tipos; el contrato único es el OpenAPI
que genera Spring (`/v3/api-docs`). Si se desea, se generará un cliente TS para el front.

## 3. Estructura del repositorio

```
pepedev-portfolio/
├── api/                          # Spring Boot (Maven) · generado en start.spring.io
│   └── src/main/java/dev/pepe1603/api/
│       ├── config/           # SecurityConfig, RedisConfig, OpenAPIConfig, S3/Storage/PublicCache props, AdminBootstrap
│       ├── controller/       # Auth, Public, Cv, Contact, FileServing y Admin* (proyectos, certificados, mensajes, perfil, storage, cuenta, totp)
│       ├── dto/              # admin, auth, common, contact, publicapi
│       ├── entity/           # User, Profile, Project, Certificate, Message, AuditEntry, AuthSession, StorageFile (+ Skill, Experience, GalleryImage: JSONB)
│       ├── enums/
│       ├── exception/        # ApiExceptionHandler y *RateLimitedException
│       ├── repository/
│       ├── security/         # JWT (filtro, servicio, blacklist), rate limiters, TOTP (secreto cifrado, códigos de recuperación), OTP de cambio de email y reset de contraseña en Redis
│       ├── service/          # negocio, StorageService, correo (MailService + plantillas), auditoría, caché pública
│       ├── util/ · validation/ · web/   # LocalizedText, validadores, JsonErrorController
│       └── PortfolioApiApplication.java
│   └── src/main/resources/
│       ├── application.yaml  # solo defaults neutros; secrets por env
│       ├── templates/mail/   # plantillas Thymeleaf del correo
│       └── db/migration/     # Flyway V1..V7
├── web/                       # Nuxt
│   ├── app/                  # pages, components, composables, layouts
│   │   └── pages/            # index, proyectos/, certificados, login, verificar, recuperar, restablecer, 403, admin/
│   ├── server/               # BFF de Nuxt
│   └── nuxt.config.ts
├── docs/
├── docker/                       # Dockerfile.api, Dockerfile.web, Caddyfile, garage.toml, entrypoint
├── docker-compose.yml            # stack completo (dev)
├── docker-compose.prod.yml       # override de producción: puertos cerrados + red `web` del Caddy central
├── scripts/                      # backup.sh, garage-init.sh
└── .env.example
```

## 4. Infraestructura

Un único VPS (Hostinger) ejecuta el compose de producción:

- El Caddy central (`/srv/caddy`, fuera de este compose) es el único con puertos públicos
  (80/443), obtiene TLS solo y llega al stack por la red Docker externa `web`.
  Rutas y subdominios en [PRODUCCION.md §7](PRODUCCION.md).
- PostgreSQL, Redis y Garage no se exponen a Internet; la API los alcanza por la red del compose.
- Firewall: solo 80/443 públicos; SSH por clave.
- Backups con `scripts/backup.sh` (pg_dump + snapshot de Garage); se recomienda copiarlos
  fuera del VPS.

## 5. Entornos

| Entorno | Cómo se ejecuta | DB / Cache / S3 | Notas |
|---|---|---|---|
| dev | `docker compose up -d --build` (o api/web en el host) | Postgres, Redis y Garage del compose | Puertos publicados en localhost |
| prod | `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build` | Los mismos, en red interna | TLS en el Caddy central |

Variables de entorno principales (plantilla completa en `.env.example`, nunca versionada):

```bash
# api (Spring Boot)
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/portfolio
SPRING_DATASOURCE_USERNAME=***
SPRING_DATASOURCE_PASSWORD=***
SPRING_DATA_REDIS_HOST=***
SPRING_DATA_REDIS_PORT=6379
SPRING_DATA_REDIS_PASSWORD=***
APP_JWT_SECRET=***
APP_JWT_REFRESH_SECRET=***
APP_CORS_ALLOWED_ORIGINS=http://localhost:3000,https://dominio.com
SPRING_MAIL_HOST=***  SPRING_MAIL_PORT=***  SPRING_MAIL_USERNAME=***  SPRING_MAIL_PASSWORD=***
APP_CONTACT_DEST_EMAIL=***
APP_S3_ENDPOINT=http://localhost:3900   # Docker: http://garage:3900
APP_S3_ACCESS_KEY=***  APP_S3_SECRET_KEY=***  APP_S3_BUCKET=portfolio  APP_S3_REGION=us-east-1
APP_STORAGE_PUBLIC_URL=https://dominio.com/files   # base de las URLs guardadas en la BD
JAVA_OPTS=-Xms128m -Xmx512m

# web (Nuxt)
NUXT_PUBLIC_API_BASE=http://localhost:8080       # prod: https://api.dominio.com
NUXT_PUBLIC_SITE_URL=http://localhost:3000       # prod: https://dominio.com
```

## 6. Despliegue

Dockerfiles multi-stage (`docker/Dockerfile.api` y `docker/Dockerfile.web`), `docker-compose.yml`
con health checks y `restart: unless-stopped`, y `docker-compose.prod.yml` como override.

1. Copiar `.env.example` a `.env` en el servidor (permisos 600) y rellenar secretos.
2. `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`.
3. Solo la primera vez: `./scripts/garage-init.sh` (bucket privado, cuotas, web pública).
4. Backups programados con `scripts/backup.sh` (cron).

Actualizar = `git pull` + repetir el paso 2 (Flyway migra al arrancar la API). Rollback:
volver al commit anterior y reconstruir. Runbook completo en [PRODUCCION.md](PRODUCCION.md).

## 7. Seguridad

- Login CRM: BCrypt, JWT access corto (~15 min) + refresh rotativo httpOnly;
  denylist de refresh revocados en Redis; rate limit por Redis (ventana fija) en login (por IP y por email), reset de contraseña (por IP),
  contacto (por IP); devuelven `429` + `Retry-After`.
  Las rutas son `/auth/**`, sin prefijo `/api`.
- Acceso por teclas combinadas = discreción de UI únicamente; la seguridad real es backend.
- CORS whitelist por variable de entorno; headers de seguridad en proxy y API.
- Uploads: validación por magic bytes y tamaño, nombres UUID, bucket público solo con lectura de imágenes y bucket **privado** para el CV (URL firmada de corta duración); el panel de Garage (3903) nunca se publica.
- Secrets nunca en git; `.env` con permisos 600 en servidores; rotación documentada.
- Auditoría de dependencias periódica (`./mvnw versions:display-dependency-updates`, Dependabot).

## 8. Observabilidad

- Spring Boot Actuator: `/actuator/health` (DB, Redis, disco), métricas básicas.
- Logs estructurados JSON, nivel configurable, rotación con logrotate.
- Monitor externo de uptime opcional (Uptime Kuma) apuntando al health check.

## 9. Pruebas

- Unitarias: JUnit 5 + Mockito (servicios, lógica de negocio). El almacenamiento se prueba
  sobre el SDK de S3 mockeado, así que la suite no necesita el servidor.
- Integración liguera en dev sin Docker: H2 en memoria con dialecto compatible;
  Testcontainers (PostgreSQL real) queda para la fase Docker/final.
- Tests que sí necesitan un servidor van marcados `...IT`, fuera de los patrones de Surefire, y
  se lanzan a mano (`-Dtest=...`). Hoy solo la migración de `uploads/` al bucket.
- E2E smoke del flujo crítico (landing → contacto) con Playwright: opcional, fase 4.
