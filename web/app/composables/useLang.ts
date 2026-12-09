// Idioma activo: alias de useI18n().locale. La API solo entiende 'es' | 'en'
// (docs/API.md), de ahí el tipo; useApi lo manda como ?lang=. Para cambiarlo
// usa setLocale() de useI18n, que además cambia el prefijo de la URL.
export type Lang = 'es' | 'en'

export function useLang(): Ref<Lang> {
  return useI18n().locale as Ref<Lang>
}
