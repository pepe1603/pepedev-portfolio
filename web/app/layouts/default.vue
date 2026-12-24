<script setup lang="ts">
// Layout por defecto: el shell (botones flotantes, contenido, pie) vive aquí y no en
// app.vue, para poder salirse del contenedor con definePageMeta({ layout: false }).
//
// Solo el contenido va dentro de un UContainer: UFooter ya renderiza el suyo por dentro. El ancho sale de --ui-container (main.css).
//
// Contacto no es ruta: es un ancla de la landing (#contacto).
// El selector de idioma cambia el locale de i18n; useLang() lo refleja y useApi lo manda como ?lang=.

// Estado compartido con AppCommandPalette y el atajo ⌘K / Ctrl+K.
const isCommandPaletteOpen = useCommandPalette()
const { t } = useI18n()
const localePath = useLocalePath()

// La web es una landing: sin barra de navegación. Solo dos grupos de botones flotantes
// en las esquinas (inicio a la izquierda; búsqueda, tema e idioma a la derecha).
// En las páginas interiores el contenido baja para no quedar bajo los botones.
const route = useRoute()
const isHome = computed(() => String(route.name ?? '').startsWith('index'))

// Atajo oculto al panel: Ctrl+Shift+U / ⌘+Shift+U. La web pública no tiene
// ningún enlace visible hacia /admin; esta es la vía de acceso. Solo se
// monta aquí (layout público), no dentro del panel.
useAdminShortcut()
</script>

<template>
  <div class="flex min-h-svh flex-col">
    <div class="fixed inset-x-0 top-0 z-50 flex items-start justify-between p-3 pointer-events-none sm:p-4">
      <!-- Inicio -->
      <UButton
        :to="localePath('/')"
        icon="i-lucide-code-xml"
        :aria-label="t('nav.home')"
        color="neutral"
        variant="outline"
        class="pointer-events-auto rounded-full bg-default/80 backdrop-blur"
      >
        <span class="hidden font-semibold sm:inline">pepedev</span>
      </UButton>

      <!-- Búsqueda (mismo estado que ⌘K / Ctrl+K), tema e idioma. -->
      <div class="pointer-events-auto flex items-center gap-1 rounded-full border border-default bg-default/80 p-1 backdrop-blur">
        <UButton
          icon="i-lucide-search"
          :aria-label="t('nav.search')"
          color="neutral"
          variant="ghost"
          class="rounded-full"
          @click="isCommandPaletteOpen = true"
        />
        <ColorModeToggle />
        <LocaleMenu />
      </div>
    </div>

    <UMain class="flex-1">
      <UContainer :class="isHome ? '' : 'pt-16'">
        <slot />
      </UContainer>
    </UMain>

    <USeparator />

    <UFooter>
      <template #left>
        <p class="text-muted text-sm">
          © {{ new Date().getFullYear() }}
        </p>
      </template>

      <template #right>
        <!-- Idioma (escritorio): globo que despliega los idiomas; en móvil va en el menú de la cabecera. -->
        <LocaleMenu
          class="hidden lg:inline-flex"
          side="top"
        />
      </template>
    </UFooter>
  </div>
</template>
