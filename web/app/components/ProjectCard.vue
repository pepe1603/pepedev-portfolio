<script setup lang="ts">
// Tarjeta de proyecto. `compact` es la versión minimalista de la home (imagen,
// título y unos pocos iconos de stack); la completa es la de /proyectos.
import { CARD_FOCO, CARD_INTERACTIVA } from '~/utils/cardStyles'

defineProps<{
  project: ProjectSummaryDTO
  compact?: boolean
}>()

const { t } = useI18n()
const localePath = useLocalePath()
const { getTechIcon } = useTechIcons()

const maxTech = 3
</script>

<template>
  <NuxtLink
    :to="localePath(`/proyectos/${project.slug}`)"
    class="block min-w-0"
    :class="CARD_FOCO"
    :aria-label="t('projects.viewProject', { title: project.title })"
  >
    <UCard
      v-if="compact"
      :ui="{ root: CARD_INTERACTIVA, body: 'p-2.5 sm:p-3 lg:p-4' }"
    >
      <div class="flex items-center gap-3 sm:gap-5">
        <NuxtImg
          v-if="project.thumbnailUrl"
          :src="project.thumbnailUrl"
          :alt="project.title"
          width="480"
          height="270"
          loading="lazy"
          class="aspect-video w-24 shrink-0 rounded-lg bg-elevated object-cover sm:w-40 sm:rounded-xl md:w-48 lg:w-56"
        />
        <div
          v-else
          class="flex aspect-video w-24 shrink-0 items-center justify-center rounded-lg bg-elevated text-muted sm:w-40 sm:rounded-xl md:w-48 lg:w-56"
          aria-hidden="true"
        >
          <UIcon
            name="i-lucide-panels-top-left"
            class="size-8 sm:size-10"
          />
        </div>

        <div class="flex min-w-0 flex-1 flex-col gap-2 sm:gap-3">
          <h3 class="line-clamp-2 text-sm font-semibold tracking-tight text-highlighted transition-colors group-hover:text-primary sm:text-base lg:text-lg">
            {{ project.title }}
          </h3>

          <ul
            v-if="project.stack.length"
            class="flex flex-wrap items-center gap-1.5 sm:gap-2"
            :aria-label="t('projects.techUsed')"
          >
            <li
              v-for="tech in project.stack.slice(0, 5)"
              :key="tech"
              :title="tech"
              class="flex size-7 items-center justify-center rounded-md sm:size-8 border border-default bg-elevated text-muted transition-colors group-hover:border-primary/40 group-hover:text-primary"
            >
              <UIcon
                :name="getTechIcon(tech)"
                class="size-3.5 sm:size-4"
              />
              <span class="sr-only">{{ tech }}</span>
            </li>
          </ul>
        </div>

        <UIcon
          name="i-lucide-rocket"
          class="hidden size-5 shrink-0 text-muted transition-transform duration-300 group-hover:-translate-y-0.5 group-hover:text-primary md:block motion-reduce:transition-none"
          aria-hidden="true"
        />
      </div>
    </UCard>

    <UCard
      v-else
      :ui="{
        root: CARD_INTERACTIVA,
        body: 'flex h-full flex-col gap-4 p-4 sm:p-5 lg:p-6'
      }"
    >
      <!-- Miniatura -->
      <div class="relative overflow-hidden rounded-xl bg-elevated">
        <NuxtImg
          v-if="project.thumbnailUrl"
          :src="project.thumbnailUrl"
          :alt="project.title"
          width="960"
          height="540"
          loading="lazy"
          class="aspect-video w-full object-cover transition-transform duration-500 group-hover:scale-[1.03] motion-reduce:transition-none"
        />

        <div
          v-else
          class="flex aspect-video w-full items-center justify-center text-muted"
          aria-hidden="true"
        >
          <UIcon
            name="i-lucide-panels-top-left"
            class="size-12"
          />
        </div>

        <div
          v-if="project.featured"
          class="absolute left-3 top-3"
        >
          <UBadge
            color="primary"
            variant="solid"
            size="sm"
          >
            <UIcon
              name="i-lucide-star"
              class="mr-1 size-3 sm:size-4"
            />
            {{ t('projects.featured') }}
          </UBadge>
        </div>
      </div>

      <!-- Información esencial -->
      <div class="flex flex-1 flex-col gap-3">
        <div class="flex items-start justify-between gap-3">
          <h2
            class="min-w-0 font-semibold tracking-tight text-highlighted transition-colors group-hover:text-primary"
            :class="compact ? 'text-base sm:text-lg' : 'text-lg sm:text-xl'"
          >
            {{ project.title }}
          </h2>

          <UIcon
            name="i-lucide-rocket"
            class="mt-1 size-5 shrink-0 text-muted transition-transform duration-300 group-hover:-translate-y-0.5 group-hover:translate-x-0.5 group-hover:text-primary motion-reduce:transition-none"
            aria-hidden="true"
          />
        </div>

        <template v-if="!compact">
          <p
            v-if="project.subtitle"
            class="text-sm font-medium text-muted"
          >
            {{ project.subtitle }}
          </p>

          <p class="line-clamp-3 text-sm leading-6 text-muted">
            {{ project.summary }}
          </p>
        </template>

        <!-- Tecnologías -->
        <div
          v-if="project.stack.length"
          class="mt-auto flex flex-wrap items-center gap-2"
          :class="compact ? '' : 'pt-3'"
          :aria-label="t('projects.techUsed')"
        >
          <div
            v-for="tech in project.stack.slice(0, maxTech)"
            :key="tech"
            class="flex items-center gap-1.5 rounded-md border border-default bg-elevated px-2.5 py-1 text-xs font-medium text-muted transition-colors group-hover:border-primary/40 group-hover:text-primary"
          >
            <UIcon
              :name="getTechIcon(tech)"
              class="size-3.5"
            />
            <span>{{ tech }}</span>
          </div>

          <div
            v-if="project.stack.length > maxTech"
            class="flex items-center justify-center rounded-md border border-default bg-elevated px-2.5 py-1 text-xs font-medium text-muted"
          >
            +{{ project.stack.length - maxTech }}
          </div>
        </div>

        <div
          v-if="!compact"
          class="flex items-center gap-2 border-t border-default pt-3 text-sm font-medium text-primary"
        >
          <span>{{ t('projects.explore') }}</span>
          <UIcon
            name="i-lucide-arrow-right"
            class="size-4 transition-transform group-hover:translate-x-1 motion-reduce:transition-none"
            aria-hidden="true"
          />
        </div>
      </div>
    </UCard>
  </NuxtLink>
</template>
