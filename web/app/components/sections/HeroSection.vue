<script setup lang="ts">
// ======================================================================
// HERO DE LA LANDING
//
// Es la adaptación del HeroSection de la plantilla: mismo UPageHero y
// mismo GradientTitle, pero con los datos del profile público en vez del
// texto de ejemplo del sistema de diseño.
//
// La etiqueta va arriba (kicker) y el nombre grande en el slot title
// porque UPageHero envuelve ese slot en un <h1>: GradientTitle va como
// span para no meter un <h1> dentro de otro <h1>.
// ======================================================================
import type { ProfilePublicDTO } from '~/utils/types'

const props = defineProps<{
  profile: ProfilePublicDTO
  cvUrl?: string
}>()

// El Hero usa nombre de pila + apellido ("José Colombio González" -> "José González"); el nombre
// completo sale en Sobre mí. shortcut: primera y última palabra, falla con dos apellidos
// ("José González Pérez" daría "José Pérez"); si hace falta, añadir un campo de nombre corto a la API.
const heroName = computed(() => {
  const words = (props.profile.fullName || 'José Colombio González').trim().split(/\s+/)
  return words.length > 2 ? `${words[0]} ${words.at(-1)}` : words.join(' ')
})

// Único CTA: el CV (misma lógica que Sobre mí, el padre pasa useCvLink).
// Proyectos, GitHub y LinkedIn ya tienen su sitio en la navegación y en las secciones.
const { t } = useI18n()

const links = computed(() => props.cvUrl
  ? [{
      label: t('profile.downloadCv'),
      href: props.cvUrl,
      target: '_blank',
      rel: 'noopener noreferrer',
      size: 'lg' as const,
      icon: 'i-lucide-file-down'
    }]
  : [])
</script>

<template>
  <UPageHero
    class="relative isolate"
    :links="links"
  >
    <template #top>
      <div
        aria-hidden="true"
        class="pointer-events-none absolute inset-0 z-10 overflow-visible"
      >
        <div
          class="absolute left-1/2 top-0 size-80
                 -translate-x-1/2 rounded-full
                 bg-primary/10 blur-3xl sm:size-96"
        />
      </div>
    </template>

    <template #headline>
      <span
        class="inline-flex items-center gap-2 rounded-full
               border border-default bg-elevated/70
               px-3 py-1.5 text-sm font-medium
               text-muted backdrop-blur"
      >
        <span
          aria-hidden="true"
          class="size-2 rounded-full bg-primary"
        />
        {{ t('hero.badge') }}
      </span>
    </template>

    <template #title>
      <GradientTitle
        as="span"
        size="xl"
      >
        {{ heroName }}
      </GradientTitle>
      <span class="mt-3 block text-2xl font-semibold text-highlighted sm:text-3xl">
        {{ t('hero.role') }}
      </span>
    </template>

    <template #description>
      <p class="mx-auto max-w-xl text-pretty">
        {{ t('hero.description') }}
      </p>
    </template>
  </UPageHero>
</template>
