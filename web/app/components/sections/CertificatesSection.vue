<script setup lang="ts">
// Certificados en la home: mosaico de tarjetas verticales (imagen arriba, emisor y año
// debajo), distinto de las filas de proyectos. Máx. 6; el listado completo está en /certificados.
const props = defineProps<{
  certificates: CertificatePublicDTO[] | null | undefined
  pending?: boolean
  error?: boolean
}>()

const { t } = useI18n()
const lang = useLang()
const localePath = useLocalePath()

const items = computed(() => (props.certificates ?? []).slice(0, 3))

const year = (iso: string | null) => iso ? new Intl.DateTimeFormat(lang.value, { year: 'numeric' }).format(new Date(`${iso}T00:00:00`)) : ''
</script>

<template>
  <UPageSection
    id="certificados"
    :headline="t('certificates.homeHeadline')"
    :title="t('certificates.title')"
    :description="t('certificates.homeDescription')"
    class="scroll-mt-24 overflow-x-clip"
  >
    <UAlert
      v-if="error"
      color="error"
      variant="subtle"
      icon="i-lucide-cloud-off"
      :title="t('certificates.loadError')"
      :description="t('common.apiDown')"
    />

    <div
      v-else-if="pending && !items.length"
      class="grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 lg:grid-cols-6"
      aria-busy="true"
    >
      <USkeleton
        v-for="n in 3"
        :key="n"
        class="h-40 rounded-2xl"
      />
    </div>

    <UAlert
      v-else-if="!items.length"
      color="neutral"
      variant="subtle"
      icon="i-lucide-award"
      :title="t('certificates.emptyTitle')"
    />

    <div
      v-else
      class="flex flex-col gap-8"
    >
      <ul class="flex flex-wrap justify-center gap-3 sm:gap-4">
        <li
          v-for="c in items"
          :key="`${c.issuer}-${c.title}`"
          data-parallax
          class="w-[calc(50%-0.375rem)] sm:w-52 lg:w-60 xl:w-64"
        >
          <NuxtLink
            :to="c.credentialUrl ?? localePath('/certificados')"
            :target="c.credentialUrl ? '_blank' : undefined"
            :rel="c.credentialUrl ? 'noopener noreferrer' : undefined"
            :aria-label="t('certificates.viewCredential', { title: c.title })"
            class="group flex h-full flex-col gap-2 rounded-2xl border border-default bg-default p-3 transition-[border-color,transform] duration-300 hover:-translate-y-0.5 hover:border-primary/50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary motion-reduce:transition-none motion-reduce:hover:transform-none"
          >
            <div class="relative flex aspect-4/3 items-center justify-center overflow-hidden rounded-xl bg-elevated">
              <NuxtImg
                v-if="c.imageUrl"
                :src="c.imageUrl"
                :alt="c.title"
                width="320"
                height="240"
                loading="lazy"
                class="size-full object-contain"
              />
              <UIcon
                v-else
                name="i-lucide-award"
                class="size-8 text-muted"
                aria-hidden="true"
              />
              <div
                v-if="c.featured"
                class="absolute left-2 top-2"
              >
                <FeaturedBadge size="md" />
              </div>
            </div>
            <h3 class="line-clamp-2 text-xs font-semibold leading-snug text-highlighted transition-colors group-hover:text-primary sm:text-sm lg:text-base">
              {{ c.title }}
            </h3>
            <p class="mt-auto truncate text-xs text-muted">
              {{ c.issuer }}<template v-if="year(c.issueDate)"> · {{ year(c.issueDate) }}</template>
            </p>
          </NuxtLink>
        </li>
      </ul>

      <div class="flex justify-center">
        <UButton
          :to="localePath('/certificados')"
          :label="t('certificates.viewAll')"
          trailing-icon="i-lucide-arrow-right"
          color="neutral"
          variant="outline"
          size="lg"
        />
      </div>
    </div>
  </UPageSection>
</template>
