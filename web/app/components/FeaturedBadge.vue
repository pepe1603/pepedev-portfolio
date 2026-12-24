<script setup lang="ts">
// Badge "Destacado": píldora translúcida con borde coral y estrella rellena. El fondo oscuro
// translúcido + texto claro se lee sobre imágenes claras y oscuras y en ambos temas.
// El brillo recorre la píldora al pasar el ratón por ella o por una tarjeta `group` que la
// contenga; solo usa transform/opacity y se oculta con prefers-reduced-motion.
// No admite clases de posición: para superponerlo, envuélvelo en un contenedor `absolute`.
withDefaults(defineProps<{ size?: 'sm' | 'md' }>(), { size: 'sm' })

const { t } = useI18n()
</script>

<template>
  <span
    class="group/badge pointer-events-none relative inline-flex items-center overflow-hidden rounded-full border border-primary/70 bg-neutral-900/55 font-medium text-white backdrop-blur-md"
    :class="size === 'md' ? 'gap-1.5 px-3.5 py-1.5 text-sm' : 'gap-1 px-2.5 py-1 text-xs'"
  >
    <!-- SVG propio: UIcon pinta máscaras CSS y no admite relleno. Trazado de lucide "star". -->
    <svg
      viewBox="0 0 24 24"
      class="fill-primary stroke-primary"
      :class="size === 'md' ? 'size-4' : 'size-3.5'"
      stroke-width="2"
      stroke-linejoin="round"
      aria-hidden="true"
    >
      <path d="M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z" />
    </svg>
    {{ t('projects.featured') }}
    <span
      aria-hidden="true"
      class="absolute inset-y-0 -left-full w-1/2 -skew-x-12 bg-linear-to-r from-transparent via-white/40 to-transparent opacity-0 transition-[transform,opacity] duration-700 ease-out group-hover:translate-x-[400%] group-hover:opacity-100 group-hover/badge:translate-x-[400%] group-hover/badge:opacity-100 motion-reduce:hidden"
    />
  </span>
</template>
