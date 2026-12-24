<script setup lang="ts">
const api = useApi()
const lang = useLang()
const { t } = useI18n()

const { data: projects, error } = await useAsyncData(
  'projects-list',
  () => api.getPublic<ProjectSummaryDTO[]>('/public/projects'),
  { watch: [lang] }
)

const VISIBLE = 8
const selectedStack = ref<string | null>(null)
const showAll = ref(false)

const groups = computed(() => buildTechGroups((projects.value ?? []).map(p => p.stack)))

// El filtro activo siempre se ve, aunque quede entre los ocultos tras "Más".
const visibleGroups = computed(() => {
  if (showAll.value) return groups.value
  const top = groups.value.slice(0, VISIBLE)
  const active = groups.value.find(g => g.key === selectedStack.value)
  return active && !top.includes(active) ? [...top.slice(0, VISIBLE - 1), active] : top
})
const hiddenCount = computed(() => groups.value.length - visibleGroups.value.length)
const selectedLabel = computed(() => groups.value.find(g => g.key === selectedStack.value)?.label ?? '')

const filteredProjects = computed(() => {
  if (!selectedStack.value) return projects.value ?? []

  return (projects.value ?? []).filter(
    project => projectHasTech(project.stack, selectedStack.value!)
  )
})

function toggleStack(key: string) {
  selectedStack.value = selectedStack.value === key ? null : key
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
          v-if="groups.length"
          :aria-label="t('projects.filterLabel')"
          class="mb-2 flex flex-col gap-3"
        >
          <div class="flex flex-wrap items-center gap-2">
            <span class="mr-1 text-sm text-muted">
              {{ t('projects.technologies') }}
            </span>

            <UButton
              :label="t('common.all')"
              :aria-pressed="selectedStack === null"
              class="h-10"
              :color="selectedStack === null ? 'primary' : 'neutral'"
              :variant="selectedStack === null ? 'soft' : 'ghost'"
              @click="selectedStack = null"
            />

            <UTooltip
              v-for="group in visibleGroups"
              :key="group.key"
              :text="group.label"
            >
              <UButton
                :aria-label="group.label"
                :aria-pressed="selectedStack === group.key"
                :color="selectedStack === group.key ? 'primary' : 'neutral'"
                :variant="selectedStack === group.key ? 'soft' : 'ghost'"
                :class="selectedStack === group.key ? 'ring-2 ring-primary' : ''"
                class="size-10 justify-center p-0"
                @click="toggleStack(group.key)"
              >
                <UIcon
                  v-if="group.icon"
                  :name="group.icon"
                  class="size-5"
                />
                <span
                  v-else
                  class="text-xs font-semibold"
                  aria-hidden="true"
                >{{ group.short }}</span>
              </UButton>
            </UTooltip>

            <UButton
              v-if="groups.length > VISIBLE"
              :label="showAll ? t('projects.less') : t('projects.more', { n: hiddenCount })"
              :aria-expanded="showAll"
              :icon="showAll ? 'i-lucide-chevron-up' : 'i-lucide-chevron-down'"
              color="neutral"
              variant="outline"
              class="h-10"
              @click="showAll = !showAll"
            />
          </div>

          <p class="text-xs text-muted">
            {{ t('projects.count', { n: filteredProjects.length }, filteredProjects.length) }}
            {{ selectedStack ? t('projects.withTech', { tech: selectedLabel }) : t('projects.published') }}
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
              ? t('projects.emptyTech', { tech: selectedLabel })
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
