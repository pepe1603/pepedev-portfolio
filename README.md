# pepedev-portfolio

Portafolio web personal orientado a reclutadores y empresas.
GitHub: <https://github.com/pepe1603>

Sitio con landing, proyectos, certificados, contacto + CV descargable (ES/EN) y un CRM
privado (acceso discreto + JWT). Backend y frontend terminados; empaquetado en Docker y CI listos,
pendiente del despliegue en el VPS.

## Stack

Nuxt 4 + Tailwind (SSR, i18n ES/EN) · Spring Boot 4.1 · Java 21 · PostgreSQL 16 · Redis 7 ·
Garage (S3) · Docker Compose + Caddy. Decisiones y justificación en
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Cómo levantarlo

```bash
# 1. Copiar los .env (no versionados) y rellenar secretos (JWT, SMTP, claves S3, Garage).
cp .env.example .env
cp web/.env.example web/.env

# 2. Levantar todo: Postgres, Redis, Garage, API y Web.
docker compose up -d --build

# 3. Solo la primera vez: bucket privado del CV, cuotas y lectura web de las imágenes.
./scripts/garage-init.sh && docker compose restart api

# API: http://localhost:8080/actuator/health · Web: http://localhost:3000
```

Producción (sin puertos publicados; TLS en el Caddy central del VPS, red Docker externa `web`):
`docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`
([docs/PRODUCCION.md](docs/PRODUCCION.md)).

Sin Docker para la app (con Postgres/Redis/Garage del compose levantados):
`cd api && ./mvnw spring-boot:run` y `cd web && pnpm install && pnpm dev`.

## Documentación

| Documento | Contenido |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | Objetivos, audiencia, requisitos funcionales y no funcionales |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Decisiones técnicas, arquitectura, entornos, seguridad, despliegue |
| [docs/API.md](docs/API.md) | Contrato de la API: auth, endpoints públicos y admin, errores, rate limiting |
| [docs/MODELO-DATOS.md](docs/MODELO-DATOS.md) | Esquema de base de datos y decisiones de diseño |
| [docs/STORAGE.md](docs/STORAGE.md) | Ficheros en Garage (S3): buckets, proxy, URLs firmadas y alternativas descartadas |
| [docs/CORREO.md](docs/CORREO.md) | Envío de correo asíncrono y alternativas descartadas |
| [docs/PRODUCCION.md](docs/PRODUCCION.md) | Runbook de despliegue: variables, Caddy, Garage, swap y backups |

## Estructura

```
api/       # Spring Boot (Maven)
web/       # Nuxt (ver web/README.md)
docs/
docker/    # Dockerfiles, Caddyfile (fragmento para el Caddy central), garage.toml
scripts/   # backup.sh, garage-init.sh
docker-compose.yml · docker-compose.prod.yml · .env.example
```
