# Guía de producción — pepedev-portfolio

Runbook para desplegar el stack (web, API, Postgres, Redis y Garage) en un VPS con
Docker Compose, detrás del Caddy central del VPS (contenedor aparte, en `/srv/caddy`). **El camino vigente es Docker: el procedimiento está en el [§7](#7-docker-en-el-vps-garage-recursos-swap-y-backups)**;
los apartados 1–6 son la referencia de variables, verificación y operación.

## 1. Arquitectura

```
Internet ── HTTPS:443 ──> Caddy ──> portfolio-web:3000      (<dominio>)
                        (central)   ├─> portfolio-api:8080      (api.<dominio>, solo rutas públicas)
                                    ├─> portfolio-garage:3902   (files.<dominio>, imágenes)
                                    └─> portfolio-garage:3900   (s3.<dominio>, URLs firmadas del CV)
api ──> postgres · redis · garage   (red interna del compose, sin puertos públicos)
```

- Caddy termina TLS y re-escribe `X-Forwarded-*`/`Host`. La API usa
  `server.forward-headers-strategy: framework`, así las cookies, links y el rate limit por IP
  ven la IP real del cliente.
- El despliegue es **solo Docker**: ya no se documenta jar + systemd.

## 2. Variables de entorno (`.env` en la raíz del repo, permiso `600`)

Copiar de `.env.example` y **ajustar**:

| Variable | Producción | Notas |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/portfolio` | el compose ya apunta al servicio `postgres` |
| `SPRING_DATASOURCE_USERNAME`/`PASSWORD` | usuario de la BD | `APP_ADMIN_*` **no** sirve para JDBC |
| `SPRING_DATA_REDIS_HOST`/`PORT`/`PASSWORD` | Redis del nodo | |
| `APP_JWT_SECRET` / `APP_JWT_REFRESH_SECRET` | `openssl rand -base64 64` (dos **distintos**) | **rotar antes de exponer**; rotar = invalidar refresh |
| `APP_JWT_REFRESH_COOKIE_SECURE` | **`true`** | imprescindible con HTTPS (la cookie solo viaja por TLS) |
| `APP_CORS_ALLOWED_ORIGINS` | `https://pepe1603-dev.com` (+ staging si aplica) | origin(s) real(es), separados por coma; **sin** `http://localhost:3000` |
| `APP_AUTH_TOTP_KEY` | `openssl rand -base64 32` | cifra el secreto TOTP. **Definirla aparte**: si falta se usa `APP_JWT_SECRET` y rotar el JWT obligaría a reactivar el TOTP. Cambiarla después invalida los secretos ya guardados (los códigos de recuperación siguen valiendo) |
| `APP_ADMIN_EMAIL` / `APP_ADMIN_SECRET` | credenciales admin reales | AdminBootstrap solo crea al admin si `users` está vacía |
| `SPRING_MAIL_*` | SMTP del buzón (Hostinger) | `SPRING_MAIL_HOST=smtp.hostinger.com`, `SPRING_MAIL_PORT=587`, `SPRING_MAIL_USERNAME=contacto@pepe1603-dev.com` y la contraseña del buzón. Límite del plan: 1000 envíos/día |
| `APP_FRONT_RESET_URL` | `https://pepe1603-dev.com/reset-password` | enlace del correo de recuperación; vacío = no se envía |
| `APP_CONTACT_DEST_EMAIL` / `APP_CONTACT_FROM_EMAIL` | los dos `contacto@pepe1603-dev.com` | si `FROM` vacío: no se notifica por mail (best-effort) |
| `APP_LOGIN_RATE_*` / `APP_CONTACT_RATE_*` | mantener defaults o endurecer | 429 + `Retry-After` |
| `APP_PUBLIC_CACHE_TTL` | `300` (segundos) | caché Redis de `/public/*` + ETag |
| `APP_S3_ENDPOINT` / `APP_S3_REGION` | `http://garage:3900` / `garage` (los pone el compose) | Garage en Docker junto a la API |
| `APP_S3_ACCESS_KEY` / `APP_S3_SECRET_KEY` | `GK$(openssl rand -hex 16)` / `openssl rand -hex 32` | clave propia de la app; Garage la crea al arrancar |
| `APP_S3_BUCKET` / `APP_S3_PRIVATE_BUCKET` | `portfolio` / `portfolio-private` | público (imágenes, 5 GB) y privado (CV) |
| `APP_S3_PUBLIC_ENDPOINT` | `https://s3.pepe1603-dev.com` | host con el que se firman las URLs del CV |
| `APP_STORAGE_PUBLIC_URL` | `https://files.pepe1603-dev.com` | imágenes servidas por el endpoint web de Garage. **Cambiarla obliga a migrar las URLs ya guardadas** en la BD |
| `GARAGE_RPC_SECRET` / `GARAGE_ADMIN_TOKEN` | `openssl rand -hex 32` / `openssl rand -base64 32` | internos de Garage |
| `NUXT_IMAGE_DOMAINS` | `files.pepe1603-dev.com` | @nuxt/image |

### `web/.env` (segundo archivo, permiso `600`)

Lo lee solo el contenedor `web`, para que no reciba los secretos de la API. Copiar de `web/.env.example`:

| Variable | Producción |
|---|---|
| `NUXT_PUBLIC_API_BASE` | `https://api.pepe1603-dev.com` |
| `NUXT_PUBLIC_SITE_URL` | `https://pepe1603-dev.com` |
| `NUXT_SESSION_PASSWORD` | `openssl rand -base64 48` |
| `NUXT_SESSION_COOKIE_SECURE` | no definirla (nunca `false` en producción) |

Notas:
- **Nunca** usar los secrets de `.env` local en producción.
- La cookie refresh manda `Secure; HttpOnly; SameSite=Lax; Path=/auth`.
- Los `SPRING_MAIL_*` vacíos/erróneos NO frenan el health salvo que el `MailHealthIndicator`
  los valide (`MANAGEMENT_HEALTH_MAIL_ENABLED=false` para omitirlo durante mantenimiento).

## 3. Build y arranque

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

Las imágenes se construyen con `docker/Dockerfile.api` y `docker/Dockerfile.web`; el entrypoint
de la API está en `docker/entrypoint.api.sh`. Sin Docker (solo desarrollo):
`cd api && ./mvnw spring-boot:run`.

## 4. Proxy TLS (Caddy)

Caddy no va en este compose: es el central del VPS (`/srv/caddy`), el único con 80/443.

- Requisito: la red Docker externa `web` (la del Caddy central) tiene que existir antes del `up`;
  si no, `docker network create web`. `web`, `api` y `garage` se unen a ella con los alias
  `portfolio-web`, `portfolio-api` y `portfolio-garage`.
- El contenido de `docker/Caddyfile` se añade a `/srv/caddy/Caddyfile`, **sustituyendo** los bloques
  actuales de `pepe1603-dev.com` y `www.pepe1603-dev.com`, y se recarga ese Caddy. Lleva el dominio
  y el bucket público (`portfolio`) literales. La tabla de hosts está en el §7.

- **No** tocar `max-file-size`/`max-request-size` del yaml (15/20 MB); los rechazos por exceso
  ya devuelven `413` ProblemDetail JSON por `ApiExceptionHandler`/`JsonErrorController`.
- Las subidas del panel van por el BFF de Nuxt (`web`), no por `api.<dominio>`.

## 5. Verificación tras el despliegue

`/actuator`, `/admin` y Swagger dan 404 desde fuera (Caddy); el health se mira dentro del VPS.

```bash
docker compose ps                                                  # todos "healthy"
curl -s https://api.pepe1603-dev.com/public/profile | jq .             # JSON público + ETag
curl -s -X POST https://api.pepe1603-dev.com/auth/login -H 'Content-Type: application/json' \
     -d '{"email":"<email-admin>","password":"<password>"}'          # 200 + Set-Cookie ...Secure
curl -s -X POST https://api.pepe1603-dev.com/contact -H 'Content-Type: application/json' -d '{}'
                                                                   # 400 ProblemDetail + errors[]
```

Checklist de seguridad visible en la respuesta del login:
- `Set-Cookie: ...; Secure; HttpOnly; SameSite=Lax; Path=/auth` ✔
- acceso por `http://` redirigido a `https://` (cortesía de Caddy) ✔
- `/swagger-ui.html` y `/actuator` no accesibles desde fuera ✔

Segundo factor (hacer **justo después** del primer login, no antes de verificar el sitio):
1. Ajustes → Seguridad → activar TOTP (QR con Google Authenticator u otra app).
2. Guardar los 10 códigos de recuperación **fuera del VPS** (se muestran una sola vez).
3. Cerrar sesión y entrar de nuevo para comprobar que pide el código.
Sin móvil ni códigos: `UPDATE users SET totp_enabled = false WHERE email = '...'` (ver docs/API.md).

## 6. Operación

- **Actualización**: `git pull` → `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`.
  Flyway aplica migraciones nuevas en arranque (la última es `V8__users_totp`; una BD nueva las aplica todas, una existente solo las que falten) (`ddl-auto: validate`; las migraciones
  **son inmutables**: nunca editar una ya aplicada).
- **Ficheros**: viven en el bucket, no en el servidor. El borrado de huérfanos es
  best-effort (tras el cambio en BD). Ya no hay un `find` de ficheros de más de 90 días: lo
  equivalente sería listar objetos del bucket cuya `lastModified` sea antigua y comprobar que
  ninguna URL de la BD los referencia. Está sin hacer a propósito (docs/STORAGE.md §4).
- **Backups**: PostgreSQL y **Garage** con `scripts/backup.sh` (ver §7); la caché Redis es
  reconstruible sola.
- **Monitor**: `/actuator/health` desde dentro de la red (incluye `db`, `redis`, `mail`).
- **Rotación de JWT**: cambiar `APP_JWT_SECRET`/`APP_JWT_REFRESH_SECRET` invalida todos los
  refresh (session de todos fuera); programarlo en horario de bajo tráfico.

## 7. Docker en el VPS: Garage, recursos, swap y backups

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
./scripts/garage-init.sh          # solo la 1.ª vez: bucket privado, cuotas, web pública
docker compose restart api        # si la API arrancó antes que el init
```

**Subdominios (Caddy, `docker/Caddyfile`)**: DNS `A` de `api.`, `files.` y `s3.` al VPS.

| Host | Destino | Qué expone |
|---|---|---|
| `<dominio>` | `portfolio-web:3000` | el front |
| `api.<dominio>` | `portfolio-api:8080` | lo público; `/admin/**`, `/actuator/**` y Swagger dan 404 desde fuera |
| `files.<dominio>` | `portfolio-garage:3902` (endpoint web) | lectura anónima del bucket **público** |
| `s3.<dominio>` | `portfolio-garage:3900` (API S3) | solo GET/HEAD firmados: las URLs del CV |

El puerto 3903 (admin de Garage) no se publica nunca. La API S3 (3900) no acepta lecturas
anónimas: las imágenes públicas van por el endpoint web (3902), no por el 3900.

**Recursos**: Postgres 512 MB / 1 CPU, Redis 128 MB (`maxmemory 96mb`), Garage 256 MB.
La API (JVM al 75 % de su límite) y la web no llevan techo todavía.

**Swap recomendado** (VPS de 2–4 GB): 2 GB y swappiness baja, para que solo actúe en picos.

```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-swap.conf && sudo sysctl --system
```

**Backups** (`scripts/backup.sh`, como root): `pg_dump` + `garage meta snapshot` + tar de
`garage/meta` y `garage/data` en `/var/backups/portfolio`, 14 días de retención.

```cron
0 3 * * * /srv/portfolio/scripts/backup.sh >> /var/log/portfolio-backup.log 2>&1
```

Para restaurar Garage, usar el snapshot de `garage/meta/snapshots/` (la copia en caliente del
LMDB no es fiable). Copiar los backups fuera del VPS (otro servidor o almacenamiento externo).

## 8. Pendiente / opcional

- `docker/Caddyfile` no fija ningún límite de tamaño de subida: el tope real lo ponen la API
  (5 MB imágenes / 10 MB CV, y 15/20 MB de multipart) y el BFF de `web`. Si se quisiera cortar
  antes, en el proxy, habría que añadirlo al Caddyfile (aún no está hecho).
