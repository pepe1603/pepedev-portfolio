/**
 * Misma regla que StorageService.baseName en la API: un fichero nuestro acaba en `<uuid>.<ext>`.
 * No se mira la ruta: en local es `<api>/files/<nombre>` y en producción `https://files.<dominio>/<nombre>`.
 */
export function esUrlDelBucket(url: string | null | undefined): boolean {
  return /\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.(jpg|png|webp|pdf)$/i.test(url ?? '')
}
