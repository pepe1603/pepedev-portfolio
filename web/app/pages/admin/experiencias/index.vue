<script setup lang="ts">
// ======================================================================
// EXPERIENCIAS
//
// Gestiona el array `experiences` del perfil: crear, editar, borrar y
// reordenar. Igual que Tecnologías, no hay CRUD propio en la API: CADA
// operación es un PUT /admin/profile completo (ver saveExperiences).
//
// El texto principal es el español y `en` guarda la traducción campo a
// campo: la web pública cae al español en lo que falte o esté en blanco.
// ======================================================================
import * as z from 'zod'
import type { TableColumn, DropdownMenuItem, FormSubmitEvent } from '@nuxt/ui'
import { toApiError, unwrapApiError } from '~/composables/useApi'
import { CARD_INTERACTIVA } from '~/utils/cardStyles'

definePageMeta({ layout: 'dashboard' })
useSeoMeta({ title: 'Experiencias · Admin' })

const api = useAdminApi()
const { notify } = useAppNotify()

// server: false por lo mismo que en /admin/tecnologias: en SSR no hay cookies.
const {
  data: profile,
  status,
  error,
  refresh
} = await useAsyncData(
  'admin-profile',
  () => api.get<AdminProfile>('/profile'),
  { server: false }
)

const loadError = computed(() => unwrapApiError(error.value))

const loadErrorMessage = computed(
  () => loadError.value?.problem.detail ?? loadError.value?.message ?? 'No se pudo conectar con el servidor'
)

const experiences = computed(() => profile.value?.experiences ?? [])

function experiencesLabel(count: number): string {
  return `${count} ${count === 1 ? 'experiencia' : 'experiencias'}`
}

// ---------------------------------------------------------------------------
// GUARDADO
//
// PUT /admin/profile reemplaza el perfil ENTERO: se reenvía todo lo demás
// tal cual se leyó y solo cambia `experiences`.
// ---------------------------------------------------------------------------
const MAX_EXPERIENCES = 50 // @Size(max = 50) en ProfileRequest.java
const saving = ref(false)

function assertProfileComplete(current: AdminProfile): void {
  const missing: string[] = []
  if (!current.fullName.trim()) missing.push('el nombre completo')
  if (!hasLocalizedText(current.headline)) missing.push('el titular bilingüe')
  if (!hasLocalizedText(current.bio)) missing.push('la biografía bilingüe')

  if (missing.length) {
    throw new Error(
      `No se puede guardar: al perfil le falta ${missing.join(' y ')}, y la API lo exige en cualquier edición del perfil.`
    )
  }
}

async function saveExperiences(next: AdminExperience[]): Promise<void> {
  const current = profile.value
  if (!current) {
    throw new Error('No hay perfil cargado todavía')
  }

  assertProfileComplete(current)

  const body: ProfileRequest = {
    version: current.version,
    fullName: current.fullName,
    headline: current.headline ?? {},
    bio: current.bio ?? {},
    location: current.location,
    githubUrl: current.githubUrl,
    linkedinUrl: current.linkedinUrl,
    emailPublic: current.emailPublic,
    websiteUrl: current.websiteUrl,
    cvUrlEs: current.cvUrlEs,
    cvUrlEn: current.cvUrlEn,
    avatarUrl: current.avatarUrl,
    skills: current.skills,
    experiences: next
  }

  profile.value = await api.put<AdminProfile>('/profile', body)
}

/** En un 400 de validación el motivo real va en errors[]; el resto solo trae detail. */
function apiMessage(error: unknown): string {
  const problem = toApiError(error).problem
  return problem.errors?.[0]?.message ?? problem.detail ?? 'No se pudieron guardar los cambios'
}

/** Aplica un cambio y lo persiste. Devuelve true si se guardó. */
async function persistExperiences(next: AdminExperience[], success: string): Promise<boolean> {
  saving.value = true
  try {
    await saveExperiences(next)
    notify(success, 'success')
    return true
  } catch (err) {
    notify(apiMessage(err), 'error')
    return false
  } finally {
    saving.value = false
  }
}

// ---------------------------------------------------------------------------
// REORDENAR: el orden del array es el de la web pública.
// ---------------------------------------------------------------------------
function canMove(experience: AdminExperience, step: -1 | 1): boolean {
  if (saving.value) return false
  const index = experiences.value.indexOf(experience)
  return index >= 0 && index + step >= 0 && index + step < experiences.value.length
}

function moveExperience(experience: AdminExperience, step: -1 | 1): Promise<boolean> {
  if (!canMove(experience, step)) {
    return Promise.resolve(false)
  }

  const next = [...experiences.value]
  const index = next.indexOf(experience)
  next.splice(index, 1)
  next.splice(index + step, 0, experience)

  return persistExperiences(next, 'Orden actualizado')
}

// ---------------------------------------------------------------------------
// TIPO Y ESTADO DE LA TRADUCCIÓN
// ---------------------------------------------------------------------------

// Los tipos para los que ExperienceSection.vue tiene icono.
const TYPES = [
  { label: 'Empleo', value: 'empleo' },
  { label: 'Proyecto', value: 'proyecto' },
  { label: 'Académico', value: 'academico' },
  { label: 'Formación', value: 'formacion' },
  { label: 'Prácticas', value: 'internship' },
  { label: 'Freelance', value: 'freelance' }
]

function typeLabel(type: string): string {
  return TYPES.find(option => option.value === type)?.label ?? type
}

const EN_KEYS = ['title', 'company', 'period', 'description'] as const

function translation(experience: AdminExperience) {
  const filled = EN_KEYS.filter(key => experience.en?.[key]?.trim()).length
  if (filled === EN_KEYS.length) return { label: 'Inglés completo', color: 'success' as const }
  if (filled) return { label: 'Inglés parcial', color: 'warning' as const }
  return { label: 'Sin traducir', color: 'neutral' as const }
}

// ---------------------------------------------------------------------------
// ALTA Y EDICIÓN (modal)
// ---------------------------------------------------------------------------
const formOpen = ref(false)
const editing = shallowRef<AdminExperience | null>(null)
const formAlert = ref('')
const formRef = ref<{ submit: () => Promise<void> } | null>(null)

const state = reactive({
  type: 'empleo',
  title: '',
  company: '',
  period: '',
  description: '',
  en: { title: '', company: '', period: '', description: '' }
})

// Un tipo desconocido guardado en la fila se ofrece tal cual, para no cambiarlo sin querer.
const typeOptions = computed(() => {
  const type = editing.value?.type
  return type === undefined || TYPES.some(option => option.value === type)
    ? TYPES
    : [...TYPES, { label: type || 'Sin tipo', value: type }]
})

function openForm(experience: AdminExperience | null) {
  editing.value = experience
  state.type = experience?.type ?? 'empleo'
  for (const key of EN_KEYS) {
    state[key] = experience?.[key] ?? ''
    state.en[key] = experience?.en?.[key] ?? ''
  }
  formAlert.value = ''
  formOpen.value = true
}

function required(message: string) {
  return z.string(message).trim().min(1, message)
}

const schema = z.object({
  title: required('El título es obligatorio'),
  company: required('La empresa o el contexto es obligatorio'),
  period: required('El periodo es obligatorio'),
  description: required('La descripción es obligatoria')
})

type ExperienceSchema = z.input<typeof schema>

function toExperience(): AdminExperience {
  // Se parte del `en` guardado para no perder claves que este formulario no conoce.
  const known: readonly string[] = EN_KEYS
  const en: Record<string, string> = Object.fromEntries([
    ...Object.entries(editing.value?.en ?? {}).filter(([key]) => !known.includes(key)),
    ...EN_KEYS.map(key => [key, state.en[key].trim()]).filter(([, value]) => value)
  ])

  return {
    title: state.title.trim(),
    company: state.company.trim(),
    period: state.period.trim(),
    type: state.type,
    description: state.description.trim(),
    en: Object.keys(en).length ? en : null
  }
}

async function onSubmit(_event: FormSubmitEvent<ExperienceSchema>) {
  formAlert.value = ''
  const experience = toExperience()

  // Identidad, no igualdad: se sustituye esta fila y no otra idéntica.
  const next = editing.value
    ? experiences.value.map(entry => (entry === editing.value ? experience : entry))
    : [...experiences.value, experience]

  saving.value = true
  try {
    await saveExperiences(next)
    notify(editing.value ? 'Cambios guardados' : 'Experiencia añadida', 'success')
    formOpen.value = false
  } catch (err) {
    formAlert.value = apiMessage(err)
  } finally {
    saving.value = false
  }
}

// ---------------------------------------------------------------------------
// BORRADO (modal de confirmación)
// ---------------------------------------------------------------------------
const deleteTarget = shallowRef<AdminExperience | null>(null)
const deleteOpen = ref(false)

function askDelete(experience: AdminExperience) {
  deleteTarget.value = experience
  deleteOpen.value = true
}

async function confirmDelete() {
  const target = deleteTarget.value
  if (!target) return

  const rest = experiences.value.filter(experience => experience !== target)

  if (await persistExperiences(rest, 'Experiencia eliminada')) {
    deleteOpen.value = false
    deleteTarget.value = null
  }
}

// ---------------------------------------------------------------------------
// TABLA
// ---------------------------------------------------------------------------
const columns: TableColumn<AdminExperience>[] = [
  { id: 'title', header: 'Experiencia' },
  { id: 'period', header: 'Periodo' },
  { id: 'type', header: 'Tipo' },
  { id: 'translation', header: 'Traducción' },
  { id: 'actions', header: '' }
]

function rowActions(row: AdminExperience): DropdownMenuItem[][] {
  // UTable guarda sus datos en un ref profundo: row.original llega como proxy y fallaría el ===.
  const experience = toRaw(row)
  return [
    [
      {
        label: 'Editar',
        icon: 'i-lucide-pencil',
        disabled: saving.value,
        onSelect: () => openForm(experience)
      },
      {
        label: 'Mover arriba',
        icon: 'i-lucide-arrow-up',
        disabled: !canMove(experience, -1),
        onSelect: () => moveExperience(experience, -1)
      },
      {
        label: 'Mover abajo',
        icon: 'i-lucide-arrow-down',
        disabled: !canMove(experience, 1),
        onSelect: () => moveExperience(experience, 1)
      },
      {
        label: 'Borrar',
        icon: 'i-lucide-trash-2',
        color: 'error',
        disabled: saving.value,
        onSelect: () => askDelete(experience)
      }
    ]
  ]
}

const atLimit = computed(() => experiences.value.length >= MAX_EXPERIENCES)
</script>

<template>
  <UDashboardPanel id="admin-experiencias">
    <template #header>
      <UDashboardNavbar title="Experiencias">
        <template #leading>
          <UDashboardSidebarCollapse />
        </template>

        <template #right>
          <ColorModeToggle />
          <UButton
            label="Añadir experiencia"
            aria-label="Añadir experiencia"
            :ui="{ label: 'hidden sm:inline' }"
            icon="i-lucide-plus"
            :disabled="!profile || atLimit"
            :title="atLimit ? `El perfil ya tiene ${MAX_EXPERIENCES} experiencias, el máximo de la API` : undefined"
            @click="openForm(null)"
          />
        </template>
      </UDashboardNavbar>
    </template>

    <template #body>
      <p
        v-if="status === 'success'"
        class="text-muted text-sm"
      >
        Se muestran en este mismo orden en la web pública. Cada cambio se guarda al instante.
        <template v-if="experiences.length">
          {{ experiencesLabel(experiences.length) }}.
        </template>
      </p>

      <UAlert
        v-if="status === 'success' && atLimit"
        color="warning"
        variant="subtle"
        icon="i-lucide-triangle-alert"
        title="Experiencias al tope"
        :description="`Este perfil ya tiene las ${MAX_EXPERIENCES} experiencias que admite la API. Para añadir otra, borra antes una.`"
      />

      <!-- Cargando. -->
      <div
        v-if="status === 'pending'"
        class="space-y-2"
        aria-hidden="true"
      >
        <USkeleton
          v-for="i in 5"
          :key="i"
          class="h-12 w-full"
        />
      </div>

      <!-- Error de carga. El 401 ya abre el modal de sesión caducada solo. -->
      <UCard
        v-else-if="error"
        variant="subtle"
      >
        <div class="flex flex-col items-start gap-3">
          <div>
            <p class="font-medium text-highlighted">
              No se pudieron cargar las experiencias
            </p>
            <p class="text-muted text-sm">
              {{ loadErrorMessage }}
            </p>
          </div>
          <UButton
            label="Reintentar"
            icon="i-lucide-refresh-cw"
            color="neutral"
            variant="soft"
            @click="refresh()"
          />
        </div>
      </UCard>

      <UCard
        v-else-if="!experiences.length"
        variant="subtle"
      >
        <div class="flex flex-col items-start gap-3">
          <div>
            <p class="font-medium text-highlighted">
              Todavía no hay experiencias
            </p>
            <p class="text-muted text-sm">
              Se muestran en la sección de experiencia de la web pública.
            </p>
          </div>
          <UButton
            label="Añadir la primera"
            icon="i-lucide-plus"
            :disabled="!profile"
            @click="openForm(null)"
          />
        </div>
      </UCard>

      <div
        v-else
        class="flex flex-col gap-3"
      >
        <!-- Tarjetas por debajo de xl, como en el resto de listados del panel. -->
        <div class="flex flex-col gap-3 xl:hidden">
          <UCard
            v-for="(experience, index) in experiences"
            :key="`${experience.company}|${experience.title}|${index}`"
            class="cursor-pointer"
            :ui="{ root: CARD_INTERACTIVA, body: 'flex flex-col gap-2' }"
            role="button"
            tabindex="0"
            :aria-label="`Editar ${experience.title}`"
            @click="openForm(experience)"
            @keydown.enter.prevent="openForm(experience)"
            @keydown.space.prevent="openForm(experience)"
          >
            <div class="flex items-start gap-3">
              <div class="flex min-w-0 flex-1 flex-col gap-2">
                <div>
                  <p class="font-medium text-highlighted transition-colors group-hover:text-primary">
                    {{ experience.title }}
                  </p>
                  <p class="text-muted text-sm">
                    {{ experience.company }} · {{ experience.period }}
                  </p>
                </div>

                <div class="flex flex-wrap items-center gap-2">
                  <UBadge
                    color="neutral"
                    variant="outline"
                    size="sm"
                  >
                    {{ typeLabel(experience.type) }}
                  </UBadge>
                  <UBadge
                    :color="translation(experience).color"
                    variant="subtle"
                    size="sm"
                  >
                    {{ translation(experience).label }}
                  </UBadge>
                </div>
              </div>
              <UIcon
                name="i-lucide-pencil"
                class="mt-1 size-4 shrink-0 text-muted transition-transform duration-300 group-hover:translate-x-0.5 group-hover:text-primary motion-reduce:transition-none"
                aria-hidden="true"
              />
            </div>

            <template #footer>
              <div
                class="flex w-full justify-end"
                @click.stop
                @keydown.stop
              >
                <UDropdownMenu
                  :items="rowActions(experience)"
                  :content="{ align: 'end' }"
                >
                  <UButton
                    label="Acciones"
                    icon="i-lucide-ellipsis"
                    color="neutral"
                    variant="soft"
                    size="sm"
                    block
                    aria-label="Acciones de la experiencia"
                  />
                </UDropdownMenu>
              </div>
            </template>
          </UCard>
        </div>

        <UTable
          class="hidden rounded-xl border border-default xl:block [&_tbody_tr]:transition-colors [&_tbody_tr:hover]:bg-elevated/50"
          :data="experiences"
          :columns="columns"
          aria-label="Listado de experiencias"
        >
          <template #title-cell="{ row }">
            <div class="max-w-md whitespace-normal">
              <p class="font-medium text-highlighted">
                {{ row.original.title }}
              </p>
              <p class="text-muted text-sm">
                {{ row.original.company }}
              </p>
            </div>
          </template>

          <template #period-cell="{ row }">
            <span class="text-muted text-sm">
              {{ row.original.period }}
            </span>
          </template>

          <template #type-cell="{ row }">
            <UBadge
              color="neutral"
              variant="outline"
              size="sm"
            >
              {{ typeLabel(row.original.type) }}
            </UBadge>
          </template>

          <template #translation-cell="{ row }">
            <UBadge
              :color="translation(row.original).color"
              variant="subtle"
              size="sm"
            >
              {{ translation(row.original).label }}
            </UBadge>
          </template>

          <template #actions-cell="{ row }">
            <UDropdownMenu
              :items="rowActions(row.original)"
              :content="{ align: 'end' }"
            >
              <UButton
                icon="i-lucide-ellipsis"
                color="neutral"
                variant="ghost"
                square
                aria-label="Acciones de la experiencia"
              />
            </UDropdownMenu>
          </template>
        </UTable>
      </div>

      <!-- Alta y edición. Se cierra con ESC o clic fuera si no hay un guardado en curso. -->
      <UModal
        v-model:open="formOpen"
        :title="editing ? 'Editar experiencia' : 'Añadir experiencia'"
        :dismissible="!saving"
        :close="!saving"
      >
        <template #body>
          <UForm
            ref="formRef"
            :schema="schema"
            :state="state"
            class="flex flex-col gap-4"
            @submit="onSubmit"
          >
            <UAlert
              v-if="formAlert"
              color="error"
              variant="subtle"
              icon="i-lucide-circle-x"
              :description="formAlert"
            />

            <UFormField
              label="Tipo"
              name="type"
            >
              <USelect
                v-model="state.type"
                :items="typeOptions"
                class="w-full"
              />
            </UFormField>

            <fieldset class="flex flex-col gap-4">
              <legend class="mb-3 font-medium text-highlighted">
                Español
              </legend>

              <UFormField
                label="Título"
                name="title"
                required
              >
                <UInput
                  v-model="state.title"
                  autofocus
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Empresa o contexto"
                name="company"
                required
              >
                <UInput
                  v-model="state.company"
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Periodo"
                name="period"
                required
              >
                <UInput
                  v-model="state.period"
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Descripción"
                name="description"
                required
              >
                <UTextarea
                  v-model="state.description"
                  :rows="4"
                  autoresize
                  class="w-full"
                />
              </UFormField>
            </fieldset>

            <fieldset class="flex flex-col gap-4 border-t border-default pt-4">
              <legend class="font-medium text-highlighted">
                Inglés (opcional)
              </legend>

              <p class="text-muted text-sm">
                Lo que dejes vacío se muestra en español en /en
              </p>

              <UFormField
                label="Título en inglés"
                name="en.title"
              >
                <UInput
                  v-model="state.en.title"
                  lang="en"
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Empresa o contexto en inglés"
                name="en.company"
              >
                <UInput
                  v-model="state.en.company"
                  lang="en"
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Periodo en inglés"
                name="en.period"
              >
                <UInput
                  v-model="state.en.period"
                  lang="en"
                  class="w-full"
                />
              </UFormField>

              <UFormField
                label="Descripción en inglés"
                name="en.description"
              >
                <UTextarea
                  v-model="state.en.description"
                  lang="en"
                  :rows="4"
                  autoresize
                  class="w-full"
                />
              </UFormField>
            </fieldset>
          </UForm>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="saving"
              @click="formOpen = false"
            />
            <UButton
              :label="editing ? 'Guardar cambios' : 'Añadir experiencia'"
              :icon="editing ? 'i-lucide-save' : 'i-lucide-plus'"
              :loading="saving"
              @click="formRef?.submit()"
            />
          </div>
        </template>
      </UModal>

      <!-- Borrado. -->
      <UModal
        v-model:open="deleteOpen"
        title="¿Borrar experiencia?"
        :dismissible="!saving"
        :close="!saving"
      >
        <template #body>
          <p
            v-if="deleteTarget"
            class="text-muted text-sm"
          >
            Se eliminará
            <span class="font-medium text-highlighted">{{ deleteTarget.title }}</span>
            ({{ deleteTarget.company }}), con su traducción, y dejará de verse en la web pública. El resto del perfil
            no se toca. Esta acción no se puede deshacer.
          </p>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="saving"
              @click="deleteOpen = false"
            />
            <UButton
              label="Borrar"
              icon="i-lucide-trash-2"
              color="error"
              :loading="saving"
              @click="confirmDelete"
            />
          </div>
        </template>
      </UModal>
    </template>
  </UDashboardPanel>
</template>
