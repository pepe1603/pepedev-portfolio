<script setup lang="ts">
// ======================================================================
// VERIFICACIÓN POR CÓDIGO (OTP)
//
// Segundo paso cuando el login responde 202. El challengeId viene por query
// (lo pone la página de login); el código son 6 dígitos que caducan junto al
// challenge en 5 minutos y admiten 5 intentos.
//
// El reenvío tiene un enfriamiento de 30 s que marca Spring con Retry-After
// en el 429; aquí se replica en local para no pedirlo dos veces.
// ======================================================================
import type { ApiError } from '~/composables/useApi'

definePageMeta({ layout: 'auth' })
const { t } = useI18n()
const waitLabel = useWaitLabel()
const localePath = useLocalePath()
useSeoMeta({ title: t('auth.verify.seoTitle'), robots: 'noindex' })

const OTP_LENGTH = 6
const RESEND_COOLDOWN_SECONDS = 30

const route = useRoute()
const auth = useAuthApi()
const { fetch: fetchSession } = useUserSession()
const { notify } = useAppNotify()

const challengeId = typeof route.query.challenge === 'string' ? route.query.challenge : ''
const redirectTarget = typeof route.query.redirect === 'string' ? route.query.redirect : '/admin'

const code = ref<number[]>([])
const error = ref('')
const loading = ref(false)
const resending = ref(false)
const cooldown = ref(0)
let cooldownTimer: ReturnType<typeof setInterval> | undefined

function startCooldown(seconds: number) {
  cooldown.value = seconds
  clearInterval(cooldownTimer)
  cooldownTimer = setInterval(() => {
    cooldown.value -= 1
    if (cooldown.value <= 0) {
      clearInterval(cooldownTimer)
    }
  }, 1000)
}

onBeforeUnmount(() => clearInterval(cooldownTimer))

async function verify() {
  const value = code.value.join('')
  if (loading.value || value.length !== OTP_LENGTH) {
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
        : t('auth.verify.wrong')
    // El código se consume en cada intento: se limpia para el siguiente.
    code.value = []
  } finally {
    loading.value = false
  }
}

async function resend() {
  if (cooldown.value > 0) {
    return
  }

  error.value = ''
  resending.value = true
  try {
    await auth.resendOtp(challengeId)
    notify(t('auth.verify.resent'))
    startCooldown(RESEND_COOLDOWN_SECONDS)
  } catch (err) {
    const problem = (err as ApiError).problem
    if (problem?.status === 429 && problem.retryAfter) {
      startCooldown(problem.retryAfter)
      error.value = t('auth.verify.retryIn', { seconds: problem.retryAfter })
    } else if (problem?.status === 401) {
      error.value = t('auth.verify.expired')
    } else {
      error.value = t('auth.verify.resendFailed')
    }
  } finally {
    resending.value = false
  }
}
</script>

<template>
  <UPageCard class="w-full max-w-md">
    <UAlert
      v-if="!challengeId"
      color="error"
      variant="subtle"
      icon="i-lucide-link-2-off"
      :title="t('auth.verify.invalidTitle')"
      :description="t('auth.verify.invalidText')"
      role="alert"
    />

    <template v-else>
      <div class="space-y-2 text-center">
        <UIcon
          name="i-lucide-mail-check"
          class="text-primary mx-auto size-10"
          aria-hidden="true"
        />
        <h1 class="text-highlighted text-xl font-semibold">
          {{ t('auth.verify.title') }}
        </h1>
        <p class="text-muted text-sm">
          {{ t('auth.verify.text') }}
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

      <form
        class="flex flex-col items-center gap-4"
        @submit.prevent="verify"
      >
        <UPinInput
          v-model="code"
          :length="OTP_LENGTH"
          type="number"
          otp
          autofocus
          :disabled="loading"
          :aria-label="t('auth.verify.codeLabel')"
          @complete="verify"
        />

        <UButton
          type="submit"
          :label="t('auth.verify.submit')"
          block
          :loading="loading"
          :disabled="code.join('').length !== OTP_LENGTH"
        />
      </form>

      <p class="text-muted text-center text-sm">
        {{ t('auth.verify.noCode') }}
        <UButton
          variant="link"
          color="primary"
          :loading="resending"
          :disabled="cooldown > 0 || loading"
          :label="cooldown > 0 ? t('auth.verify.resendIn', { seconds: cooldown }) : t('auth.verify.resend')"
          @click="resend"
        />
      </p>
    </template>

    <template #footer>
      <ULink
        :to="localePath('/login')"
        class="text-primary font-medium"
      >
        {{ t('auth.backToLogin') }}
      </ULink>
    </template>
  </UPageCard>
</template>
