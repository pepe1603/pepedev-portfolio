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
// ======================================================================
import type { NuxtError } from '#app'

const props = defineProps<{ error: NuxtError }>()
const { t } = useI18n()
const localePath = useLocalePath()

// 404 = recurso o ruta inexistente; el resto se trata como fallo general.
const title = computed(() => (props.error.statusCode === 404 ? t('error.notFound') : t('error.generic')))

// import.meta.dev no puede ir en el template (expresión de Vue, no JS
// puro): se resuelve aquí una vez.
const isDev = import.meta.dev

// error.vue sustituye a app.vue entero, así que sin esto la pestaña se
// quedaría sin título; se repite la marca aquí a mano porque en este
// momento no hay layout ni head global que lo aporte.
// htmlAttrs.lang se repite aquí: el que pone app.vue no existe mientras se pinta el error.
const lang = useLang()
useHead({ title: () => `${title.value} — pepedev`, htmlAttrs: { lang } })

function backHome() {
  clearError({ redirect: localePath('/') })
}
</script>

<template>
  <UApp>
    <UContainer class="flex min-h-svh flex-col items-center justify-center gap-4 text-center">
      <p class="text-highlighted text-7xl font-bold">
        {{ error.statusCode }}
      </p>

      <h1 class="text-2xl font-semibold">
        {{ title }}
      </h1>

      <p
        v-if="error.statusMessage"
        class="text-muted"
      >
        {{ error.statusMessage }}
      </p>

      <UButton
        :label="t('error.backHome')"
        icon="i-lucide-house"
        @click="backHome"
      />

      <!-- El stack solo en dev: en producción es ruido y no debe salir. -->
      <pre
        v-if="isDev && error.stack"
        class="text-dimmed max-w-full overflow-x-auto text-left text-xs"
      >{{ error.stack }}</pre>
    </UContainer>
  </UApp>
</template>
