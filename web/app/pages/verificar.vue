<script setup lang="ts">
// ======================================================================
// VERIFICACIÓN EN DOS PASOS (TOTP)
//
// Segundo paso cuando el login responde 202. El challengeId viene por query
// (lo pone la página de login). Se acepta el código de 6 dígitos de la app
// autenticadora (casillas numéricas) o un código de recuperación (un solo uso, otro modo). El challenge caduca
// en 5 minutos y admite 5 intentos.
// ======================================================================
import type { ApiError } from '~/composables/useApi'

definePageMeta({ layout: 'auth' })
const { t } = useI18n()
const waitLabel = useWaitLabel()
const localePath = useLocalePath()
useSeoMeta({ title: t('auth.verify.seoTitle'), robots: 'noindex' })

// Refleja APP_AUTH_OTP_MAX_ATTEMPTS (5 por defecto). Solo es para avisar: el límite
// real lo aplica Spring, que borra el challenge al agotarlo.
const MAX_ATTEMPTS = 5

const route = useRoute()
const auth = useAuthApi()
const { fetch: fetchSession } = useUserSession()
const { notify } = useAppNotify()

const challengeId = typeof route.query.challenge === 'string' ? route.query.challenge : ''
const redirectTarget = safeRedirect(route.query.redirect)

const PIN_LENGTH = 6
// Código de la app: 6 casillas numéricas (autocompletado de SMS/gestor con `otp`, sin envío
// automático al completar). Los códigos de recuperación son alfanuméricos y no caben en ellas,
// así que tienen su propio modo con el campo de texto de siempre.
const pin = ref<number[]>([])
const recoveryCode = ref('')
const useRecovery = ref(false)
const code = computed(() => useRecovery.value ? recoveryCode.value.trim() : pin.value.join(''))
const canSubmit = computed(() => useRecovery.value ? !!code.value : code.value.length === PIN_LENGTH)
const error = ref('')
const loading = ref(false)
const attempts = ref(0)
// Challenge agotado o caducado: no hay nada que reintentar, solo volver a iniciar sesión.
const locked = ref(false)

/** 401 = código incorrecto (o challenge ya muerto): cuenta el intento y avisa de los que quedan. */
function wrongMessage() {
  attempts.value += 1
  const left = MAX_ATTEMPTS - attempts.value
  if (left <= 0) {
    locked.value = true
    return t('auth.verify.exhausted')
  }
  return t('auth.verify.wrongLeft', { n: left }, left)
}

async function verify() {
  const value = code.value
  if (loading.value || !canSubmit.value) {
    return
  }

  error.value = ''
  loading.value = true
  try {
    await auth.verifyOtp(challengeId, value)
    await fetchSession()
    notify(t('auth.verify.signedIn'))
    await navigateTo(redirectTarget)
  } catch (err) {
    const problem = (err as ApiError).problem
    error.value = problem?.status === 429 && problem.retryAfter
      ? t('auth.tooMany', { wait: waitLabel(problem.retryAfter) })
      : problem?.status === 503
        ? t('auth.unavailable')
        : problem?.status === 401
          ? wrongMessage()
          : t('auth.verify.wrong')
    pin.value = []
    recoveryCode.value = ''
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <UPageCard class="w-full max-w-md">
    <div
      v-if="!challengeId"
      class="flex flex-col gap-4"
    >
      <UAlert
        color="error"
        variant="subtle"
        icon="i-lucide-link-2-off"
        :title="t('auth.verify.invalidTitle')"
        :description="t('auth.verify.invalidText')"
        role="alert"
      />
      <UButton
        :to="localePath('/login')"
        :label="t('auth.verify.restart')"
        icon="i-lucide-log-in"
        block
      />
    </div>

    <template v-else>
      <div class="space-y-2 text-center">
        <UIcon
          name="i-lucide-smartphone"
          class="text-primary mx-auto size-10"
          aria-hidden="true"
        />
        <h1 class="text-highlighted text-xl font-semibold">
          {{ t('auth.verify.totpTitle') }}
        </h1>
        <p class="text-muted text-sm">
          {{ useRecovery ? t('auth.verify.recoveryText') : t('auth.verify.totpText') }}
        </p>
      </div>

      <UAlert
        v-if="error"
        color="error"
        variant="subtle"
        icon="i-lucide-circle-x"
        :title="error"
        role="alert"
      />

      <UButton
        v-if="locked"
        :to="localePath('/login')"
        :label="t('auth.verify.restart')"
        icon="i-lucide-log-in"
        block
      />

      <form
        v-if="!locked"
        class="flex flex-col gap-4"
        @submit.prevent="verify"
      >
        <UPinInput
          v-if="!useRecovery"
          v-model="pin"
          :length="PIN_LENGTH"
          type="number"
          otp
          autofocus
          size="xl"
          class="justify-center"
          :disabled="loading"
          :aria-label="t('auth.verify.totpLabel')"
        />

        <UInput
          v-else
          v-model="recoveryCode"
          autofocus
          autocomplete="off"
          class="w-full"
          :disabled="loading"
          :placeholder="t('auth.verify.recoveryPlaceholder')"
          :aria-label="t('auth.verify.recoveryLabel')"
        />

        <UButton
          type="submit"
          :label="t('auth.verify.submit')"
          block
          :loading="loading"
          :disabled="!canSubmit"
        />

        <UButton
          type="button"
          :label="useRecovery ? t('auth.verify.useApp') : t('auth.verify.useRecovery')"
          color="neutral"
          variant="link"
          class="self-center"
          :disabled="loading"
          @click="useRecovery = !useRecovery"
        />
      </form>

      <!-- Sin slot #footer condicional: con v-if provocaba un hydration mismatch en UPageCard
           (error 500 al recargar). Sin challenge o con el challenge muerto ya hay un botón a /login. -->
      <div
        v-if="!locked"
        class="border-default flex justify-center border-t pt-4"
      >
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
