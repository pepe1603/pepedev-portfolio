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
    :description="t('projects.homeDescription')"
    class="scroll-mt-24 overflow-x-clip"
  >
    <template #title>
      <NuxtLink
        :to="localePath('/proyectos')"
        class="rounded-md transition-colors hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-primary"
      >
        {{ t('projects.title') }}
      </NuxtLink>
    </template>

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
      class="mx-auto flex w-full max-w-3xl flex-col gap-3 sm:gap-4"
      aria-busy="true"
    >
      <USkeleton
        v-for="n in 3"
        :key="n"
        class="h-20 rounded-2xl sm:h-28"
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
      <div class="mx-auto flex w-full max-w-3xl flex-col gap-3 sm:gap-4">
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
