import type { ProfilePublicDTO } from '~/utils/types'

// Enlace al CV en el idioma activo. El PDF es privado (bucket sin acceso web): el botón va a
// GET /public/cv/{lang}, que redirige a una URL firmada de pocos minutos. Las URLs del DTO solo
// dicen si hay CV subido; enlazarlas directamente daría 404. Devuelve null si no hay CV.
export function useCvLink(profile: MaybeRefOrGetter<ProfilePublicDTO | null | undefined>) {
  const lang = useLang()
  const { apiBase } = useRuntimeConfig().public

  return computed(() => {
    const p = toValue(profile)
    const has = lang.value === 'en' ? p?.cvUrlEn : p?.cvUrlEs
    return has ? `${apiBase}/public/cv/${lang.value}` : null
  })
}
