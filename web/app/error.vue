<script setup lang="ts">
// ======================================================================
// PÁGINA DE ERROR GLOBAL
//
// La plantilla no traía una, así que un createError (por ejemplo el 404
// de /proyectos/[slug]) habría pintado la página de error genérica de
// Nuxt, fuera del tema del sitio. Este componente sustituye a app.vue
// entero cuando algo lanza un error, así que lleva su propio <UApp> y no
// depende del layout: es lo único que se renderiza en ese momento.
//
// clearError borra el estado del error y navega; sin el redirect, el
// usuario quedaría en la página de error aunque pulse el botón.
//
// El statusMessage de Nuxt/Nitro es técnico y a veces incluye la ruta
// ("Page not found: /foo"), así que al visitante se le da un texto propio
// según el código y el mensaje crudo solo sale en desarrollo. En 5xx se ofrece
// reintentar (recarga la misma URL), que en 404 no tendría sentido.
// ======================================================================
import type { NuxtError } from '#app'

const props = defineProps<{ error: NuxtError }>()
const { t } = useI18n()
const localePath = useLocalePath()

// 404 = recurso o ruta inexistente; el resto se trata como fallo general.
const is404 = computed(() => props.error.statusCode === 404)
const title = computed(() => (is404.value ? t('error.notFound') : t('error.generic')))
const description = computed(() => (is404.value ? t('error.notFoundText') : t('error.genericText')))
const icon = computed(() => (is404.value ? 'i-lucide-compass' : 'i-lucide-triangle-alert'))

// import.meta.dev no puede ir en el template (expresión de Vue, no JS
// puro): se resuelve aquí una vez.
const isDev = import.meta.dev

// error.vue sustituye a app.vue entero, así que sin esto la pestaña se
// quedaría sin título; se repite la marca aquí a mano porque en este
// momento no hay layout ni head global que lo aporte.
// htmlAttrs.lang se repite aquí: el que pone app.vue no existe mientras se pinta el error.
const lang = useLang()
useHead({
  title: () => `${title.value} — pepedev`,
  htmlAttrs: { lang },
  meta: [{ name: 'robots', content: 'noindex' }]
})

function backHome() {
  clearError({ redirect: localePath('/') })
}

function retry() {
  reloadNuxtApp()
}
</script>

<template>
  <UApp>
    <UContainer class="flex min-h-svh flex-col items-center justify-center gap-4 text-center">
      <div class="bg-primary/10 flex size-16 items-center justify-center rounded-full">
        <UIcon
          :name="icon"
          class="text-primary size-8"
          aria-hidden="true"
        />
      </div>

      <p class="text-highlighted text-7xl font-bold">
        {{ error.statusCode }}
      </p>

      <h1 class="text-2xl font-semibold">
        {{ title }}
      </h1>

      <p class="text-muted max-w-md">
        {{ description }}
      </p>

      <p
        v-if="isDev && error.statusMessage"
        class="text-dimmed text-xs"
      >
        {{ error.statusMessage }}
      </p>

      <div class="flex flex-col gap-2 sm:flex-row">
        <UButton
          :label="t('error.backHome')"
          icon="i-lucide-house"
          @click="backHome"
        />
        <UButton
          v-if="!is404"
          :label="t('error.retry')"
          icon="i-lucide-refresh-cw"
          color="neutral"
          variant="subtle"
          @click="retry"
        />
      </div>

      <!-- El stack solo en dev: en producción es ruido y no debe salir. -->
      <pre
        v-if="isDev && error.stack"
        class="text-dimmed max-w-full overflow-x-auto text-left text-xs"
      >{{ error.stack }}</pre>
    </UContainer>
  </UApp>
</template>
