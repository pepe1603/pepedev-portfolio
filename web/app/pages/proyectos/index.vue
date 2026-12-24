<script setup lang="ts">
const api = useApi()
const lang = useLang()
const { t } = useI18n()

const { data: projects, error } = await useAsyncData(
  'projects-list',
  () => api.getPublic<ProjectSummaryDTO[]>('/public/projects'),
  { watch: [lang] }
)

const selectedStack = ref<string | null>(null)

const stackOptions = computed(() => {
  const set = new Set<string>()

  for (const project of projects.value ?? []) {
    for (const tech of project.stack) {
      set.add(tech)
    }
  }

  return [...set].sort((a, b) => a.localeCompare(b))
})

const filteredProjects = computed(() => {
  if (!selectedStack.value) return projects.value ?? []

  return (projects.value ?? []).filter(
    project => project.stack.includes(selectedStack.value!)
  )
})

function toggleStack(tech: string) {
  selectedStack.value = selectedStack.value === tech ? null : tech
}

useSeoMeta({
  title: () => t('projects.seoTitle'),
  description: () => t('projects.seoDescription')
})
</script>

<template>
  <UPage>
    <UPageHeader
      :title="t('projects.title')"
      :description="t('projects.description')"
    />

    <UPageBody>
      <UAlert
        v-if="error"
        color="error"
        variant="subtle"
        icon="i-lucide-cloud-off"
        :title="t('projects.loadError')"
        :description="t('common.apiDown')"
        class="my-8"
      />

      <template v-else>
        <!-- Filtros -->
        <section
          v-if="stackOptions.length"
          :aria-label="t('projects.filterLabel')"
          class="mb-2 flex flex-col gap-3"
        >
          <div class="flex flex-wrap items-center gap-2">
            <span class="mr-1 text-sm text-muted">
              {{ t('projects.technologies') }}
            </span>

            <UButton
              :label="t('common.all')"
              size="sm"
              :color="selectedStack === null ? 'primary' : 'neutral'"
              :variant="selectedStack === null ? 'soft' : 'ghost'"
              @click="selectedStack = null"
            />

            <UButton
              v-for="tech in stackOptions"
              :key="tech"
              :label="tech"
              size="sm"
              :color="selectedStack === tech ? 'primary' : 'neutral'"
              :variant="selectedStack === tech ? 'soft' : 'ghost'"
              @click="toggleStack(tech)"
            />
          </div>

          <p class="text-xs text-muted">
            {{ t('projects.count', { n: filteredProjects.length }, filteredProjects.length) }}
            {{ selectedStack ? t('projects.withTech', { tech: selectedStack }) : t('projects.published') }}
          </p>
        </section>

        <!-- Estado vacío -->
        <UAlert
          v-if="!filteredProjects.length"
          color="neutral"
          variant="subtle"
          :icon="selectedStack ? 'i-lucide-search-x' : 'i-lucide-folder-open'"
          :title="
            selectedStack
              ? t('projects.emptyTech', { tech: selectedStack })
              : t('projects.empty')
          "
          :description="
            selectedStack
              ? t('projects.emptyTechHint')
              : t('projects.emptyHint')
          "
          class="my-8"
        >
          <template
            v-if="selectedStack"
            #actions
          >
            <UButton
              :label="t('projects.showAll')"
              color="neutral"
              variant="outline"
              size="sm"
              @click="selectedStack = null"
            />
          </template>
        </UAlert>

        <!-- Grid -->
        <div
          v-else
          class="grid grid-cols-1 gap-6 py-8 sm:grid-cols-2 sm:gap-7 xl:gap-8"
        >
          <ProjectCard
            v-for="project in filteredProjects"
            :key="project.slug"
            :project="project"
          />
        </div>
      </template>
    </UPageBody>
  </UPage>
</template>
