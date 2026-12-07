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
// Refleja APP_AUTH_OTP_MAX_ATTEMPTS (5 por defecto). Solo es para avisar: el límite
// real lo aplica Spring, que borra el challenge al agotarlo. Los reenvíos no lo reinician.
const MAX_ATTEMPTS = 5

const route = useRoute()
const auth = useAuthApi()
const { fetch: fetchSession } = useUserSession()
const { notify } = useAppNotify()

const challengeId = typeof route.query.challenge === 'string' ? route.query.challenge : ''
const redirectTarget = safeRedirect(route.query.redirect)

// 'totp': código de la app o de recuperación, sin reenvío por correo.
const isTotp = route.query.method === 'totp'

const code = ref<number[]>([])
const totpCode = ref('')
const error = ref('')
const loading = ref(false)
const resending = ref(false)
const cooldown = ref(0)
const attempts = ref(0)
// Challenge agotado o caducado: no hay nada que reintentar, solo volver a iniciar sesión.
const locked = ref(false)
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
  const value = isTotp ? totpCode.value.trim() : code.value.join('')
  if (loading.value || (isTotp ? !value : value.length !== OTP_LENGTH)) {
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
    // El código se consume en cada intento: se limpia para el siguiente.
    code.value = []
    totpCode.value = ''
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
      locked.value = true
      error.value = t('auth.verify.expired')
    } else if (problem?.status === 503) {
      error.value = t('auth.unavailable')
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
          :name="isTotp ? 'i-lucide-smartphone' : 'i-lucide-mail-check'"
          class="text-primary mx-auto size-10"
          aria-hidden="true"
        />
        <h1 class="text-highlighted text-xl font-semibold">
          {{ isTotp ? t('auth.verify.totpTitle') : t('auth.verify.title') }}
        </h1>
        <p class="text-muted text-sm">
          {{ isTotp ? t('auth.verify.totpText') : t('auth.verify.text') }}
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
        class="flex flex-col items-center gap-4"
        @submit.prevent="verify"
      >
        <UInput
          v-if="isTotp"
          v-model="totpCode"
          autofocus
          autocomplete="one-time-code"
          inputmode="text"
          class="w-full"
          :disabled="loading"
          :placeholder="t('auth.verify.totpPlaceholder')"
          :aria-label="t('auth.verify.totpLabel')"
        />
        <UPinInput
          v-else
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
          :disabled="isTotp ? !totpCode.trim() : code.join('').length !== OTP_LENGTH"
        />
      </form>

      <p
        v-if="!locked && !isTotp"
        class="text-muted text-center text-sm"
      >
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
