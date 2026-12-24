<script setup lang="ts">
// ======================================================================
// RECUPERAR CONTRASEÑA (solicitud)
//
// Pide el email y llama al BFF, que responde 202 siempre para no revelar si
// la cuenta existe. Por eso, tanto si el email está registrado como si no,
// se muestra el mismo aviso de "revisa tu correo".
//
// El email tecleado sí se reutiliza en el aviso de éxito: nombrarlo no revela
// nada (lo acaba de escribir el propio usuario) y evita el "¿a qué correo?",
// que es la duda típica al no saber a qué bandeja mirar. Desde ahí se puede
// volver a intentarlo con otro email.
// ======================================================================
import * as z from 'zod'
import type { AuthFormField, FormSubmitEvent } from '@nuxt/ui'
import type { ApiError } from '~/composables/useApi'

definePageMeta({ layout: 'auth' })
const { t } = useI18n()
const waitLabel = useWaitLabel()
const localePath = useLocalePath()
useSeoMeta({ title: t('auth.recover.seoTitle'), robots: 'noindex' })

const auth = useAuthApi()

// Email que trae el login; el campo sigue siendo editable.
const route = useRoute()
const emailFromLogin = typeof route.query.email === 'string' ? route.query.email : ''

const fields: AuthFormField[] = [
  {
    name: 'email',
    type: 'email',
    label: t('auth.email'),
    placeholder: t('auth.emailPh'),
    required: true,
    autocomplete: 'username',
    autofocus: true,
    defaultValue: emailFromLogin
  }
]

const schema = z.object({
  email: z.email(t('auth.errEmail'))
})
type Schema = z.output<typeof schema>

const sent = ref(false)
// Email al que se envió el enlace; solo se usa para el aviso de éxito.
const sentTo = ref('')
const formError = ref('')

const sentDescription = computed(() => sentTo.value
  ? t('auth.recover.sentTo', { email: sentTo.value })
  : t('auth.recover.sentGeneric'))

// Reenvío: el correo puede tardar o caer en spam. El enfriamiento local evita
// pulsar en bucle y gastar el límite por IP (APP_RESET_RATE_MAX_IP).
const RESEND_COOLDOWN_SECONDS = 60
// Una sola cuenta atrás para todo: el enfriamiento normal del reenvío (kind = null) y los
// bloqueos del servidor, 'rate' (429) y 'down' (503). En los bloqueos el aviso cuenta en vivo
// y se desactiva el botón de enviar o reenviar hasta que acabe.
const cooldown = ref(0)
const lockKind = ref<'rate' | 'down' | null>(null)
const resending = ref(false)
let cooldownTimer: ReturnType<typeof setInterval> | undefined

function startCooldown(seconds: number, kind: 'rate' | 'down' | null = null) {
  cooldown.value = seconds
  lockKind.value = kind
  clearInterval(cooldownTimer)
  cooldownTimer = setInterval(() => {
    cooldown.value -= 1
    if (cooldown.value <= 0) {
      clearInterval(cooldownTimer)
      lockKind.value = null
    }
  }, 1000)
}

const lockMessage = computed(() => cooldown.value > 0 && lockKind.value
  ? t(lockKind.value === 'down' ? 'auth.unavailableWait' : 'auth.recover.tooMany', { wait: waitLabel(cooldown.value) })
  : '')
const lockIcon = computed(() => lockKind.value === 'down' ? 'i-lucide-cloud-off' : 'i-lucide-lock')
// Lo que se pinta en la alerta de error: el bloqueo vivo manda sobre el último error.
const alertText = computed(() => lockMessage.value || formError.value)

onBeforeUnmount(() => clearInterval(cooldownTimer))

/** Mensaje de error de un fallo; en 429 y 503 arranca el bloqueo y no hace falta texto fijo. */
function errorMessage(error: unknown) {
  const problem = (error as ApiError).problem
  // El 429 trae los segundos de espera en Retry-After, no en el body.
  if (problem?.status === 429 && problem.retryAfter) {
    startCooldown(problem.retryAfter, 'rate')
    return ''
  }
  if (problem?.status === 503) {
    // Spring manda Retry-After: 5; si no llegara, se usa el mismo valor.
    startCooldown(problem.retryAfter ?? 5, 'down')
    return ''
  }
  return t('auth.recover.failed')
}

async function onSubmit(event: FormSubmitEvent<Schema>) {
  formError.value = ''

  try {
    await auth.requestPasswordReset(event.data.email)
    sentTo.value = event.data.email
    sent.value = true
    startCooldown(RESEND_COOLDOWN_SECONDS)
  } catch (error) {
    formError.value = errorMessage(error)
  }
}

async function resend() {
  if (cooldown.value > 0 || resending.value) {
    return
  }
  formError.value = ''
  resending.value = true
  try {
    await auth.requestPasswordReset(sentTo.value)
    startCooldown(RESEND_COOLDOWN_SECONDS)
  } catch (error) {
    formError.value = errorMessage(error)
  } finally {
    resending.value = false
  }
}

/** Vuelve al formulario para probar con otro email. */
function reset() {
  clearInterval(cooldownTimer)
  cooldown.value = 0
  lockKind.value = null
  sent.value = false
  sentTo.value = ''
  formError.value = ''
}
</script>

<template>
  <UPageCard class="w-full max-w-md">
    <div
      v-if="sent"
      class="flex flex-col gap-4"
    >
      <UAlert
        color="success"
        variant="subtle"
        icon="i-lucide-mail-check"
        :title="t('auth.recover.sentTitle')"
        :description="sentDescription"
        role="status"
      />

      <p class="text-muted text-center text-sm">
        {{ t('auth.recover.spamHint') }}
      </p>

      <UAlert
        v-if="alertText"
        color="error"
        variant="subtle"
        :icon="lockMessage ? lockIcon : 'i-lucide-circle-x'"
        :title="alertText"
        role="alert"
      />

      <UButton
        color="neutral"
        variant="subtle"
        block
        icon="i-lucide-send"
        :loading="resending"
        :disabled="cooldown > 0"
        :label="cooldown > 0 ? t('auth.recover.resendIn', { wait: waitLabel(cooldown) }) : t('auth.recover.resend')"
        @click="resend"
      />

      <!-- Acción secundaria dentro del bloque de éxito, con icono y aspecto de botón. -->
      <UButton
        color="neutral"
        variant="ghost"
        block
        icon="i-lucide-pencil-line"
        :label="t('auth.recover.otherEmail')"
        @click="reset"
      />
    </div>

    <UAuthForm
      v-else
      :schema="schema"
      :fields="fields"
      :title="t('auth.recover.title')"
      :description="t('auth.recover.description')"
      icon="i-lucide-key-round"
      :submit="{ label: t('auth.recover.submit'), block: true, disabled: cooldown > 0 }"
      loading-auto
      @submit="onSubmit"
    >
      <template #validation>
        <UAlert
          v-if="alertText"
          color="error"
          variant="subtle"
          :icon="lockMessage ? lockIcon : 'i-lucide-circle-x'"
          :title="alertText"
          role="alert"
        />
      </template>
    </UAuthForm>

    <template #footer>
      <div class="flex justify-center">
        <ULink
          :to="localePath('/login')"
          class="text-primary inline-flex items-center gap-1.5 font-medium"
        >
          <UIcon
            name="i-lucide-arrow-left"
            class="size-4"
            aria-hidden="true"
          />
          {{ t('auth.backToLogin') }}
        </ULink>
      </div>
    </template>
  </UPageCard>
</template>
