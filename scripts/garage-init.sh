#!/bin/sh
# Prepara Garage tras el primer `docker compose up` (se puede repetir sin romper nada).
# El bucket público y su clave ya los crea Garage al arrancar (--default-bucket, con
# APP_S3_BUCKET / APP_S3_ACCESS_KEY / APP_S3_SECRET_KEY del .env). Aquí se añade lo demás:
# bucket privado del CV, permisos, cuotas y lectura web del bucket público.
set -eu
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a

PUBLIC=${APP_S3_BUCKET:-portfolio}
PRIVATE=${APP_S3_PRIVATE_BUCKET:-portfolio-private}
g() { docker compose exec -T garage /garage "$@"; }

g bucket info "$PRIVATE" >/dev/null 2>&1 || g bucket create "$PRIVATE"
g bucket allow --read --write --owner "$PRIVATE" --key "$APP_S3_ACCESS_KEY"

# 5 GB para las imágenes; el CV ocupa poco (10 MB máx. por fichero).
g bucket set-quotas --max-size 5GiB "$PUBLIC"
g bucket set-quotas --max-size 200MiB "$PRIVATE"

# Lectura anónima SOLO del bucket público (files.<dominio> → garage:3902).
g bucket website --allow "$PUBLIC"

g bucket info "$PUBLIC"
g bucket info "$PRIVATE"
echo "Garage listo. Reinicia la API si arrancó antes que esto: docker compose restart api"
