# pepedev-portfolio

Portafolio web personal orientado a reclutadores y empresas.
GitHub: <https://github.com/pepe1603>

Desarrollo de `web` y `api` **terminado** en `develop`; ahora en la fase de **empaquetado con
Docker** (rama `feature/docker`), a falta de CI y del despliegue en el VPS de producción. El
desarrollo diario se hace en local (sin Docker, para no saturar la laptop) consumiendo
PostgreSQL y Redis remotos.

## Stack

| Capa | Tecnología |
|---|---|
| Frontend | Nuxt 3 + TailwindCSS (SSR/SSG híbrido, i18n ES/EN) |
| Backend | Spring Boot 4.1 · Java 21 · Maven |
| Seguridad | Spring Security + JWT (access/refresh), BCrypt |
| Persistencia | JPA / Hibernate + Flyway (migraciones versionadas) |
| Base de datos | PostgreSQL |
| Caché / rate limiting | Redis |
| Almacenamiento | Garage (S3) en el compose: bucket público (imágenes) y privado (CV, URLs firmadas) |
| Docs API | springdoc-openapi (Swagger UI) |
| Empaquetado | Docker + docker compose (en curso, `feature/docker`) |

> Decisión: Spring Boot sobre NestJS/Express porque ya domino Spring (JWT, Hibernate).
> Detalles en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Secciones del sitio

- **Landing**: hero, sobre mí, skills, experiencia, destacados.
- **Proyectos**: listado con filtros + detalle por slug (galería, rol, retos, repo/demo).
- **Certificados y cursos**: emisor, fecha, credencial verificable.
- **Contacto + CV**: formulario protegido y descarga de CV en PDF (ES/EN).
- **CRM privado**: acceso discreto por combinación de teclas + auth JWT.

## Infraestructura

| Nodo | Rol |
|---|---|
| Laptop | Desarrollo de `web` y `api` sin Docker, con un S3 local para los ficheros (o el Garage del compose) |
| VPS Terramount (miniOS) | Entorno de desarrollo: aloja **PostgreSQL y Redis** que consume la laptop; además almacén de artefactos y backups |
| VPS Hostinger | Producción oficial: front + API + proxy TLS + PostgreSQL + Redis, cuando todo funcione localmente |

## Documentación

| Documento | Contenido |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | Objetivos, audiencia, requisitos funcionales y no funcionales, modelo de datos |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Decisiones técnicas, arquitectura, infraestructura, entornos, seguridad, despliegue |
| [docs/ROADMAP.md](docs/ROADMAP.md) | Fases del desarrollo con checklists |
| [docs/SETUP-FASE0-API.md](docs/SETUP-FASE0-API.md) | Guía paso a paso: Initializr, dependencias, secretos y primer arranque |
| [docs/CORREO.md](docs/CORREO.md) | Por qué el envío es asíncrono y en un hilo propio, y qué alternativas se descartaron |
| [docs/STORAGE.md](docs/STORAGE.md) | Por qué los ficheros van a un bucket S3 (Garage) servido por proxy, y qué alternativas se descartaron |

## Estructura

```
pepedev-portfolio/
├── api/              # Spring Boot (generado en start.spring.io)
├── web/             # Nuxt 3 + TailwindCSS
├── docs/
├── docker/          # Dockerfiles, Caddyfile, garage.toml (+ docker-compose*.yml en la raíz)
├── scripts/         # backup.sh, garage-init.sh
├── .env.example
├── .gitignore
└── README.md
```

## Docker (desarrollo / despliegue)

```bash
# 1. Copiar los .env (no versionados) a partir de los .example y rellenar secretos
#    (JWT, SMTP, clave de Garage APP_S3_ACCESS_KEY/SECRET_KEY, GARAGE_RPC_SECRET...).
cp .env.example .env
cp web/.env.example web/.env

# 2. Levantar todo: Postgres, Redis, Garage (storage S3), API y Web.
docker compose up -d --build

# 3. Solo la primera vez: bucket privado del CV, cuotas y lectura web de las imágenes.
./scripts/garage-init.sh && docker compose restart api

# API:   http://localhost:8080/actuator/health
# Web:   http://localhost:3000
```

Producción (Caddy con TLS, sin puertos internos expuestos):
`docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`.
Subdominios, límites de recursos, swap y backups (`scripts/backup.sh`) en
[docs/PRODUCCION.md §7](docs/PRODUCCION.md). Storage: [docs/STORAGE.md §9](docs/STORAGE.md).

## Comandos de desarrollo (sin Docker)

```bash
# API (puerto 8080) — requiere DATABASE_URL apuntando a Terramount
cd api && ./mvnw spring-boot:run

# Web (puerto 3000)
cd web && pnpm install && pnpm dev
```
