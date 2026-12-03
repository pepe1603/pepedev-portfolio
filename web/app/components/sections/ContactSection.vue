<script setup lang="ts">
import { z } from 'zod'

interface ContactLink {
  label: string
  to: string
  icon: string
}

interface Props {
  links?: ContactLink[]
}

const props = withDefaults(defineProps<Props>(), {
  links: () => []
})

const api = useApi()
const toast = useToast()
const { t } = useI18n()

const schema = computed(() => z.object({
  name: z.string()
    .min(2, { error: t('contact.errors.nameMin') })
    .max(120, { error: t('contact.errors.nameMax') }),
  email: z.email({ error: t('contact.errors.emailInvalid') })
    .max(320, { error: t('contact.errors.emailMax') }),
  subject: z.string()
    .min(1, { error: t('contact.errors.subjectMin') })
    .max(160, { error: t('contact.errors.subjectMax') }),
  body: z.string()
    .min(10, { error: t('contact.errors.bodyMin') })
    .max(5000, { error: t('contact.errors.bodyMax') }),
  website: z.string().max(200).optional()
}))

type State = z.infer<typeof schema.value>

const state = reactive<State>({
  name: '',
  email: '',
  subject: '',
  body: '',
  website: ''
})

const form = useTemplateRef('form')
const isSending = ref(false)

async function onSubmit({ data }: { data: State }) {
  isSending.value = true

  try {
    await api.post('/contact', data)

    toast.add({
      title: t('contact.toast.sentTitle'),
      description: t('contact.toast.sentDesc'),
      icon: 'i-lucide-circle-check',
      color: 'success'
    })

    Object.assign(state, {
      name: '',
      email: '',
      subject: '',
      body: '',
      website: ''
    })

    form.value?.clear()
  } catch (error) {
    const problem = error instanceof ApiError ? error.problem : null

    if (problem?.status === 400 && problem.errors?.length) {
      form.value?.setErrors(
        problem.errors
          .filter(entry => entry.field)
          .map(entry => ({
            name: entry.field as string,
            message: entry.message
          }))
      )

      toast.add({
        title: t('contact.toast.reviewTitle'),
        description: t('contact.toast.apiRejected'),
        icon: 'i-lucide-triangle-alert',
        color: 'warning'
      })
    } else if (problem?.status === 429) {
      toast.add({
        title: t('contact.toast.tooManyTitle'),
        description: problem.retryAfter
          ? t('contact.toast.retryIn', { n: problem.retryAfter })
          : t('contact.toast.retrySoon'),
        icon: 'i-lucide-clock',
        color: 'warning'
      })
    } else {
      toast.add({
        title: t('contact.toast.failTitle'),
        description: problem?.detail ?? t('contact.toast.failDesc'),
        icon: 'i-lucide-circle-x',
        color: 'error'
      })
    }
  } finally {
    isSending.value = false
  }
}

function onError({ errors }: {
  errors: { name?: string, message: string }[]
}) {
  toast.add({
    title: t('contact.toast.reviewTitle'),
    description: t('contact.toast.fieldsNeedAttention', errors.length),
    icon: 'i-lucide-triangle-alert',
    color: 'warning'
  })
}
</script>

<template>
  <UPageSection
    id="contacto"
    :headline="t('contact.headline')"
    :title="t('contact.title')"
    :description="t('contact.description')"
    class="scroll-mt-24"
  >
    <div class="grid items-start gap-8 lg:grid-cols-[0.8fr_1.2fr] lg:gap-12">
      <!-- Presentación y enlaces configurables -->
      <div class="flex flex-col gap-6">
        <UCard>
          <div class="flex items-start gap-4">
            <div
              class="flex size-12 shrink-0 items-center justify-center
                     rounded-xl bg-primary/10 text-primary"
            >
              <UIcon
                name="i-lucide-message-circle"
                class="size-6"
              />
            </div>

            <div class="space-y-2">
              <h3 class="font-semibold">
                {{ t('contact.cardTitle') }}
              </h3>

              <p class="text-sm leading-6 text-muted">
                {{ t('contact.cardText') }}
              </p>
            </div>
          </div>
        </UCard>

        <div
          v-if="props.links.length"
          class="space-y-4"
        >
          <h3 class="text-sm font-semibold text-muted">
            {{ t('contact.findMe') }}
          </h3>

          <UButton
            v-for="link in props.links"
            :key="link.to"
            :to="link.to"
            :target="link.to.startsWith('http') ? '_blank' : undefined"
            :rel="link.to.startsWith('http') ? 'noopener noreferrer' : undefined"
            :label="link.label"
            :icon="link.icon"
            trailing-icon="i-lucide-arrow-up-right"
            color="neutral"
            variant="outline"
            block
            class="justify-start"
          />
        </div>
      </div>

      <!-- Formulario: se conserva su integración con POST /contact -->
      <UCard>
        <template #header>
          <div class="flex items-center gap-3">
            <div
              class="flex size-10 shrink-0 items-center justify-center
                     rounded-lg bg-primary/10 text-primary"
            >
              <UIcon
                name="i-lucide-mail"
                class="size-5"
              />
            </div>

            <div>
              <h3 class="font-semibold">
                {{ t('contact.formTitle') }}
              </h3>

              <p class="text-sm text-muted">
                {{ t('contact.required') }}
              </p>
            </div>
          </div>
        </template>

        <UForm
          ref="form"
          :schema="schema"
          :state="state"
          class="flex flex-col gap-5"
          @submit="onSubmit"
          @error="onError"
        >
          <div class="grid gap-5 sm:grid-cols-2">
            <UFormField
              :label="t('contact.name')"
              name="name"
              required
            >
              <UInput
                v-model="state.name"
                :placeholder="t('contact.namePh')"
                icon="i-lucide-user"
                autocomplete="name"
                class="w-full"
              />
            </UFormField>

            <UFormField
              :label="t('contact.email')"
              name="email"
              required
            >
              <UInput
                v-model="state.email"
                type="email"
                inputmode="email"
                :placeholder="t('contact.emailPh')"
                icon="i-lucide-mail"
                autocomplete="email"
                class="w-full"
              />
            </UFormField>
          </div>

          <UFormField
            :label="t('contact.subject')"
            name="subject"
            required
          >
            <UInput
              v-model="state.subject"
              :placeholder="t('contact.subjectPh')"
              icon="i-lucide-message-square"
              class="w-full"
            />
          </UFormField>

          <UFormField
            :label="t('contact.message')"
            name="body"
            required
            :description="t('contact.messageHint')"
          >
            <UTextarea
              v-model="state.body"
              :rows="6"
              :placeholder="t('contact.messagePh')"
              class="w-full"
            />
          </UFormField>

          <!-- Honeypot anti-spam -->
          <UFormField
            name="website"
            class="hidden"
          >
            <UInput
              v-model="state.website"
              tabindex="-1"
              autocomplete="off"
            />
          </UFormField>

          <div class="border-t border-default pt-5 flex flex-col justify-center items-center">
            <UButton
              type="submit"
              :label="t('contact.send')"
              icon="i-lucide-send"
              :loading="isSending"
              size="lg"
            />

            <p class="mt-3 sm:mt-6 text-center text-xs text-muted">
              {{ t('contact.privacy') }}
            </p>
          </div>
        </UForm>
      </UCard>
    </div>
  </UPageSection>
</template>
