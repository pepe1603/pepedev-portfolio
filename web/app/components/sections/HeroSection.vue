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

// CTA principal: ancla a la sección de proyectos de esta misma página.
// Secundario: CV (misma lógica que Sobre mí, el padre pasa useCvLink).
// Iconos sociales: solo si el perfil tiene la URL.
const { t } = useI18n()
const localePath = useLocalePath()

const links = computed(() => [
  {
    label: t('hero.viewProjects'),
    to: localePath('/#proyectos'),
    size: 'lg' as const,
    icon: 'i-lucide-folder-kanban'
  },
  ...(props.cvUrl
    ? [{
        label: t('profile.downloadCv'),
        href: props.cvUrl,
        target: '_blank',
        rel: 'noopener noreferrer',
        size: 'lg' as const,
        color: 'neutral' as const,
        variant: 'outline' as const,
        icon: 'i-lucide-file-down'
      }]
    : []),
  ...[
    { url: props.profile.githubUrl, icon: 'i-simple-icons-github', label: 'GitHub' },
    { url: props.profile.linkedinUrl, icon: 'i-simple-icons-linkedin', label: 'LinkedIn' }
  ].filter(s => s.url).map(s => ({
    'to': s.url!,
    'target': '_blank',
    'rel': 'noopener noreferrer',
    'icon': s.icon,
    'aria-label': s.label,
    'size': 'lg' as const,
    'color': 'neutral' as const,
    'variant': 'ghost' as const
  }))
])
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
        {{ profile.fullName || 'José Colombio González' }}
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
