<script setup lang="ts">
// ======================================================================
// /certificados — listado público
//
// GET /public/certificates?lang=... acepta filtros combinables (AND) en
// el SERVIDOR: kind ('certificate' | 'course', en minúsculas) e issuer
// (igualdad exacta). A diferencia de /proyectos, aquí el filtro viaja en
// la petición (docs/API.md), así que cada cambio re-lanza el fetch: sin
// `watch` sobre los refs, la lista seguiría filtrada con los parámetros
// anteriores.
//
// Los chips de kind solo pueden llevar los valores válidos del contrato:
// un kind distinto devuelve 400, y aquí no hay manera de enviarlo.
//
// Un filtro sin resultados NO es error: la API devuelve `200 []`, y la
// UI lo distingue de un fallo real por el `error` de useAsyncData.
// ======================================================================
import { CARD_INTERACTIVA } from '~/utils/cardStyles'

const api = useApi()
const lang = useLang()
const { t } = useI18n()

// null = sin filtro ("Todos").
const kind = ref<'certificate' | 'course' | null>(null)
const issuer = ref<string | null>(null)

const { data: certificates, error } = await useAsyncData(
  'certificates-list',
  () => {
    const params: Record<string, string> = {}

    if (kind.value) params.kind = kind.value
    if (issuer.value) params.issuer = issuer.value

    return api.getPublic<CertificatePublicDTO[]>('/public/certificates', params)
  },
  { watch: [lang, kind, issuer] }
)

// Las etiquetas de la interfaz siguen en español (decisión de esta fase;
// la traducción completa es la Fase 4), pero los VALORES del filtro son
// los del contrato.
const kindLabels = computed<Record<string, string>>(() => ({
  certificate: t('certificates.kinds.certificate'),
  course: t('certificates.kinds.course')
}))

// Los emisores salen de los resultados actuales: si kind ya está activo,
// solo aparecen emisores de ese tipo. "Todos" siempre está a un click,
// que es como se sale de un filtro sin resultados.
const issuerOptions = computed(() => {
  const set = new Set<string>()

  for (const certificate of certificates.value ?? []) {
    set.add(certificate.issuer)
  }

  return [...set].sort((a, b) => a.localeCompare(b))
})

function toggleKind(value: 'certificate' | 'course') {
  kind.value = kind.value === value ? null : value
}

function toggleIssuer(value: string) {
  issuer.value = issuer.value === value ? null : value
}

// 'yyyy-MM-dd' del backend a fecha legible en el idioma activo.
function formatDate(iso: string): string {
  const locale = lang.value === 'en' ? 'en' : 'es'

  return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', year: 'numeric' })
    .format(new Date(`${iso}T00:00:00`))
}

// Línea de emisor + fechas. Se compone en el script para no partir el
// texto en trozos de template con espacios colgando.
function metaLine(certificate: CertificatePublicDTO): string {
  const parts = [certificate.issuer]

  if (certificate.issueDate) parts.push(formatDate(certificate.issueDate))
  if (certificate.expiryDate) parts.push(t('certificates.until', { date: formatDate(certificate.expiryDate) }))

  return parts.join(' · ')
}

/**
 * Certificado seleccionado para mostrar en el modal.
 * null significa que el modal está cerrado.
 */
const selectedCertificate = ref<CertificatePublicDTO | null>(null)

function openCertificate(certificate: CertificatePublicDTO) {
  selectedCertificate.value = certificate
}

function closeCertificate() {
  selectedCertificate.value = null
}

useSeoMeta({
  title: () => t('certificates.seoTitle'),
  description: () => t('certificates.seoDescription')
})
</script>

<template>
  <UPage>
    <UPageHeader
      :title="t('certificates.title')"
      :description="t('certificates.description')"
    />

    <UPageBody>
      <UAlert
        v-if="error"
        color="error"
        variant="subtle"
        icon="i-lucide-cloud-off"
        :title="t('certificates.loadError')"
        :description="t('common.apiDown')"
        class="my-8"
      />

      <template v-else>
        <!-- Filtro por tipo -->
        <div class="flex flex-wrap items-center gap-2">
          <span class="text-muted text-sm">{{ t('certificates.type') }}</span>

          <UButton
            :label="t('common.all')"
            size="xs"
            :color="!kind ? 'primary' : 'neutral'"
            :variant="!kind ? 'soft' : 'ghost'"
            @click="kind = null"
          />

          <UButton
            v-for="(label, value) in kindLabels"
            :key="value"
            :label="label"
            size="xs"
            :color="kind === value ? 'primary' : 'neutral'"
            :variant="kind === value ? 'soft' : 'ghost'"
            @click="toggleKind(value as 'certificate' | 'course')"
          />
        </div>

        <!-- Filtro por emisor -->
        <div
          v-if="issuerOptions.length"
          class="mt-3 flex flex-wrap items-center gap-2"
        >
          <span class="text-muted text-sm">{{ t('certificates.issuerLabel') }}</span>

          <UButton
            :label="t('common.all')"
            size="xs"
            :color="!issuer ? 'primary' : 'neutral'"
            :variant="!issuer ? 'soft' : 'ghost'"
            @click="issuer = null"
          />

          <UButton
            v-for="name in issuerOptions"
            :key="name"
            :label="name"
            size="xs"
            :color="issuer === name ? 'primary' : 'neutral'"
            :variant="issuer === name ? 'soft' : 'ghost'"
            @click="toggleIssuer(name)"
          />
        </div>

        <!-- Estado vacío -->
        <UAlert
          v-if="!certificates?.length"
          color="neutral"
          variant="subtle"
          icon="i-lucide-award"
          :title="t('certificates.emptyTitle')"
          :description="t('certificates.emptyHint')"
          class="my-8"
        />

        <!-- Grid de certificados -->
        <div
          v-if="certificates?.length"
          class="grid grid-cols-1 gap-6 py-8 sm:grid-cols-2 sm:gap-7 lg:grid-cols-3 xl:gap-8"
        >
          <UCard
            v-for="certificate in certificates"
            :key="certificate.title"
            :ui="{
              root: CARD_INTERACTIVA,
              body: 'flex h-full flex-col gap-4 p-4 sm:p-5 lg:p-6'
            }"
            role="button"
            tabindex="0"
            :aria-label="t('certificates.viewDetailsOf', { title: certificate.title })"
            @click="openCertificate(certificate)"
            @keydown.enter.prevent="openCertificate(certificate)"
            @keydown.space.prevent="openCertificate(certificate)"
          >
            <!-- Miniatura -->
            <div class="relative overflow-hidden rounded-xl bg-elevated">
              <NuxtImg
                v-if="certificate.imageUrl"
                :src="certificate.imageUrl"
                :alt="certificate.title"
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
                  name="i-lucide-award"
                  class="size-12"
                />
              </div>

              <div
                v-if="certificate.featured"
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
                  class="min-w-0 text-lg font-semibold tracking-tight text-highlighted transition-colors group-hover:text-primary sm:text-xl"
                >
                  {{ certificate.title }}
                </h2>

                <UBadge
                  color="neutral"
                  variant="subtle"
                  size="sm"
                  class="shrink-0"
                >
                  {{ kindLabels[certificate.kind] ?? certificate.kind }}
                </UBadge>
              </div>

              <!-- Emisor y fechas -->
              <p class="text-sm font-medium text-muted">
                {{ metaLine(certificate) }}
              </p>

              <div
                class="mt-auto flex items-center gap-2 border-t border-default pt-3 text-sm font-medium text-primary"
              >
                <span>{{ t('certificates.viewDetails') }}</span>
                <UIcon
                  name="i-lucide-arrow-right"
                  class="size-4 transition-transform group-hover:translate-x-1 motion-reduce:transition-none"
                  aria-hidden="true"
                />
              </div>
            </div>
          </UCard>
        </div>

        <!-- Modal de detalles -->
        <UModal
          :open="selectedCertificate !== null"
          :title="selectedCertificate?.title ?? ''"
          :ui="{
            content: 'sm:max-w-4xl',
            body: 'p-0 sm:p-0'
          }"
          @update:open="(open) => !open && closeCertificate()"
        >
          <template #body>
            <div
              v-if="selectedCertificate"
              class="flex flex-col gap-5 p-4 sm:p-6"
            >
              <!-- Imagen completa -->
              <NuxtImg
                v-if="selectedCertificate.imageUrl"
                :src="selectedCertificate.imageUrl"
                :alt="selectedCertificate.title"
                width="960"
                height="540"
                class="min-h-80 sm:max-h-full w-full rounded-xl object-contain bg-muted"
              />

              <div
                v-else
                class="flex h-40 items-center justify-center rounded-xl bg-elevated text-muted"
                aria-hidden="true"
              >
                <UIcon
                  name="i-lucide-award"
                  class="size-16"
                />
              </div>

              <!-- Tipo y destacado -->
              <div class="flex flex-wrap items-center gap-2">
                <UBadge
                  color="neutral"
                  variant="subtle"
                >
                  {{ kindLabels[selectedCertificate.kind] ?? selectedCertificate.kind }}
                </UBadge>

                <UBadge
                  v-if="selectedCertificate.featured"
                  color="primary"
                  variant="soft"
                >
                  <UIcon
                    name="i-lucide-star"
                    class="mr-1 size-3.5"
                  />
                  {{ t('projects.featured') }}
                </UBadge>
              </div>

              <!-- Información completa disponible -->
              <dl class="grid gap-4 sm:grid-cols-2">
                <div class="flex flex-col gap-1">
                  <dt class="text-sm text-muted">
                    {{ t('certificates.issuer') }}
                  </dt>
                  <dd class="font-medium text-highlighted">
                    {{ selectedCertificate.issuer }}
                  </dd>
                </div>

                <div class="flex flex-col gap-1">
                  <dt class="text-sm text-muted">
                    {{ t('certificates.issueDate') }}
                  </dt>
                  <dd class="text-highlighted">
                    {{
                      selectedCertificate.issueDate
                        ? formatDate(selectedCertificate.issueDate)
                        : t('certificates.notAvailable')
                    }}
                  </dd>
                </div>

                <div class="flex flex-col gap-1">
                  <dt class="text-sm text-muted">
                    {{ t('certificates.expiryDate') }}
                  </dt>
                  <dd class="text-highlighted">
                    {{
                      selectedCertificate.expiryDate
                        ? formatDate(selectedCertificate.expiryDate)
                        : t('certificates.noExpiry')
                    }}
                  </dd>
                </div>
              </dl>

              <!-- Credencial -->
              <div
                v-if="selectedCertificate.credentialUrl"
                class="border-t border-default pt-4"
              >
                <UButton
                  :href="selectedCertificate.credentialUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  color="primary"
                  variant="solid"
                  icon="i-lucide-external-link"
                  trailing
                  block
                >
                  {{ t('certificates.viewCredential') }}
                </UButton>
              </div>
            </div>
          </template>
        </UModal>
      </template>
    </UPageBody>
  </UPage>
</template>
