// https://nuxt.com/docs/api/configuration/nuxt-config
// El tsconfig de este fichero no carga @types/node; solo se lee process.env.
declare const process: { env: Record<string, string | undefined> }

export default defineNuxtConfig({
  modules: [
    '@nuxt/eslint',
    '@nuxt/ui',
    '@nuxt/fonts',
    '@nuxt/image',
    '@vueuse/nuxt',
    '@vueuse/motion/nuxt',
    'vue3-carousel-nuxt',
    'nuxt-auth-utils',
    'nuxt-qrcode',
    '@nuxtjs/i18n'
  ],

  // Sin pathPrefix, una seccion en components/sections/HeroSection.vue se
  // importa como <HeroSection /> y no como <SectionsHeroSection />.
  components: [
    { path: '~/components', pathPrefix: false }
  ],

  devtools: {
    enabled: false
  },

  css: ['~/assets/css/main.css'],

  // El cambio de tema se anima con View Transitions (ver ColorModeToggle.vue),
  // asi que las transiciones CSS de Nuxt UI tienen que estar apagadas durante
  // el cambio. En true, @nuxtjs/color-mode inyecta
  // `* { transition: none !important }` al cambiar de tema y lo retira al
  // siguiente frame.
  //
  // En false, que es el default, el fondo sigue su transicion de color
  // mientras la API captura el estado NUEVO: la instantanea sale a medio
  // camino entre los dos temas, y el reveal circular muestra el tema viejo
  // encima del viejo. El tema no cambia hasta que termina la transicion, y
  // de golpe. Por eso va en true, y no por estetica.
  colorMode: {
    disableTransition: true
  },

  // El experimental.componentDetection de la plantilla (['Modal', 'Drawer'],
  // para que los temas no dependieran de las secciones demo) se va con esas
  // secciones: UModal se sigue usando en AppCommandPalette como referencia
  // estática, y el escáner lo ve sin ayuda.

  // El host de la API nunca se escribe a mano en un componente: sale de aqui
  // y se lee con useRuntimeConfig().public.apiBase (ver composables/useApi.ts).
  // El nombre de la variable que lo sobreescribe es NUXT_PUBLIC_API_BASE: nuxt
  // convierte la ruta del config a SCREAMING_SNAKE_CASE (public.apiBase →
  // PUBLIC_API_BASE) y le pone el prefijo NUXT_.
  runtimeConfig: {
    // Base interna de la API para las llamadas que hace el servidor de Nitro
    // (BFF /auth/**, /admin/**). En Docker apunta al servicio `api` de la
    // red interna; en local cae al mismo valor que public.apiBase. Se
    // sobreescribe con NUXT_API_BASE_SERVER.
    apiBaseServer: '',
    // nuxt-auth-utils sella la sesion —incluido el access token y el refresh
    // token que devuelve Spring— en una cookie httpOnly cifrada con AES-GCM.
    // La clave sale de NUXT_SESSION_PASSWORD (32+ caracteres, obligatoria) y
    // el JWT nunca llega al navegador: solo viaja a la API desde el servidor.
    session: {
      // El refresh token de Spring vive 7 dias (APP_JWT_REFRESH_TTL). La
      // cookie de sesion se alinea con el para no obligar a reautenticar
      // antes de que el refresh caduque por su cuenta.
      maxAge: 60 * 60 * 24 * 7,
      cookie: {
        // Secure por defecto (solo viaja por HTTPS). Se declara aqui para que
        // Nuxt registre la clave y permita sobreescribirla con
        // NUXT_SESSION_COOKIE_SECURE (en dev sobre http se pone en false).
        secure: true
      }
    },
    public: {
      apiBase: 'http://localhost:8080',
      // Dominio del sitio para canonical, Open Graph, sitemap y robots.
      // El nombre de la variable que lo sobreescribe es NUXT_PUBLIC_SITE_URL
      // (siteUrl → SITE_URL), ya alineada en .env.example.
      siteUrl: 'http://localhost:3000'
    }
  },

  // A proposito no hay routeRules con prerender: prerenderear '/' hace que
  // nitro emita solo output estatico, y en estatico no hay runtime que sirva
  // las variantes de ipx, asi que /_ipx daba 404. Con SSR el handler de ipx
  // viaja al build y las imagenes se optimizan tambien en produccion.

  compatibilityDate: '2026-06-30',

  eslint: {
    config: {
      stylistic: {
        commaDangle: 'never',
        braceStyle: '1tbs'
      }
    }
  },

  fonts: {
    families: [
      { name: 'Inter', weights: [400, 600, 700, 900] }
    ]
  },

  // ES es el idioma por defecto y vive en `/`; EN cuelga de `/en/...`. Los JSON
  // se cargan en diferido desde i18n/locales. useLang() es un alias de
  // useI18n().locale, así que useApi sigue mandando 'es' | 'en' a la API.
  i18n: {
    locales: [
      { code: 'es', language: 'es-ES', name: 'Español', file: 'es.json' },
      { code: 'en', language: 'en-US', name: 'English', file: 'en.json' }
    ],
    defaultLocale: 'es',
    strategy: 'prefix_except_default',
    baseUrl: process.env.NUXT_PUBLIC_SITE_URL ?? 'http://localhost:3000',
    // El panel no se traduce: sin ruta /en/admin y fuera de la detección de idioma.
    customRoutes: 'config',
    pages: {
      'admin/ajustes/index': false,
      'admin/certificados/[id]': false,
      'admin/certificados/index': false,
      'admin/certificados/nuevo': false,
      'admin/experiencias/index': false,
      'admin/index': false,
      'admin/medios/index': false,
      'admin/mensajes/index': false,
      'admin/perfil/index': false,
      'admin/proyectos/[id]': false,
      'admin/proyectos/index': false,
      'admin/proyectos/nuevo': false,
      'admin/tecnologias/iconos/index': false,
      'admin/tecnologias/index': false
    },
    detectBrowserLanguage: { useCookie: true, cookieKey: 'i18n_lang', redirectOn: 'no prefix', alwaysRedirect: true }
  },

  // ipx es el proveedor por defecto y optimiza en local, sin servicios
  // externos: recorta, convierte y sirve la imagen ya ajustada al srcset.
  image: {
    quality: 80,
    format: ['avif', 'webp'],
    // Sin esta lista, una URL absoluta se devuelve tal cual sin pasar por ipx:
    // la imagen se ve igual, pero sin srcset, sin avif y sin placeholder, y
    // ningun aviso en consola. El host tiene que ir aqui, no la URL entera.
    // picsum.photos responde 302 a fastly.picsum.photos e ipx valida el host
    // despues del redirect, asi que van los dos.
    // localhost:8080 va porque las URLs que la API devuelve (avatar, miniatura,
    // galeria) apuntan a su propio host via APP_STORAGE_PUBLIC_URL.
    // En producción las imágenes salen de files.<dominio> (Garage, bucket público): ese host
    // llega por NUXT_IMAGE_DOMAINS al compilar (lista separada por comas).
    domains: ['4kwallpapers.com', 'picsum.photos', 'fastly.picsum.photos', 'localhost:8080',
      ...(process.env.NUXT_IMAGE_DOMAINS ?? '').split(',').map(d => d.trim()).filter(Boolean)]
  }
})
