<script setup lang="ts">
// Proyectos en la home: versión minimalista (máx. 3, tarjetas compactas) que
// remite a /proyectos. Recibe los datos por props; la página gestiona la carga.
const props = defineProps<{
  projects: ProjectSummaryDTO[] | null | undefined
  pending?: boolean
  error?: boolean
}>()

const { t } = useI18n()
const localePath = useLocalePath()

const items = computed(() => (props.projects ?? []).slice(0, 3))
</script>

<template>
  <UPageSection
    id="proyectos"
    :headline="t('projects.homeHeadline')"
    :title="t('projects.title')"
    :description="t('projects.homeDescription')"
    class="scroll-mt-24"
  >
    <UAlert
      v-if="error"
      color="error"
      variant="subtle"
      icon="i-lucide-cloud-off"
      :title="t('projects.loadError')"
      :description="t('common.apiDown')"
    />

    <div
      v-else-if="pending && !items.length"
      class="grid grid-cols-1 gap-6 sm:grid-cols-3"
      aria-busy="true"
    >
      <USkeleton
        v-for="n in 3"
        :key="n"
        class="h-64 rounded-2xl"
      />
    </div>

    <UAlert
      v-else-if="!items.length"
      color="neutral"
      variant="subtle"
      icon="i-lucide-folder-open"
      :title="t('projects.empty')"
      :description="t('projects.emptyHint')"
    />

    <div
      v-else
      class="flex flex-col gap-8"
    >
      <div class="grid grid-cols-1 gap-6 sm:grid-cols-3">
        <div
          v-for="project in items"
          :key="project.slug"
          data-parallax
        >
          <ProjectCard
            :project="project"
            compact
          />
        </div>
      </div>

      <div class="flex justify-center">
        <UButton
          :to="localePath('/proyectos')"
          :label="t('projects.viewAll')"
          trailing-icon="i-lucide-arrow-right"
          color="neutral"
          variant="outline"
          size="lg"
        />
      </div>
    </div>
  </UPageSection>
</template>

<style scoped>
/* Parallax suave solo con CSS (scroll-driven animations): las columnas
   laterales se desplazan un poco más que la central. Sin soporte o con
   prefers-reduced-motion no se aplica nada. */
@supports (animation-timeline: view()) {
  @media (min-width: 640px) and (prefers-reduced-motion: no-preference) {
    [data-parallax] {
      animation: parallax-shift linear both;
      animation-timeline: view();
    }
    [data-parallax]:nth-child(odd) { --shift: 28px; }
    [data-parallax]:nth-child(even) { --shift: 8px; }
    @keyframes parallax-shift {
      from { transform: translateY(var(--shift)); }
      to { transform: translateY(calc(var(--shift) * -1)); }
    }
  }
}
</style>
