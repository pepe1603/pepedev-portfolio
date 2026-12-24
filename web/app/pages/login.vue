<script setup lang="ts">
// ======================================================================
// PÁGINA DE LOGIN
//
// Habla con el BFF (/api/auth/login), no con Spring. Si el OTP está activo,
// el login responde 202 con un challengeId y se salta a /verificar; si no,
// la cookie sellada ya está puesta y se entra al panel.
// ======================================================================
import * as z from 'zod'
import type { AuthFormField, FormSubmitEvent } from '@nuxt/ui'
import type { ApiError } from '~/composables/useApi'

definePageMeta({ layout: 'auth' })
const { t } = useI18n()
const waitLabel = useWaitLabel()
const localePath = useLocalePath()
useSeoMeta({ title: t('auth.login.seoTitle'), robots: 'noindex' })

const route = useRoute()
const auth = useAuthApi()
const { fetch: fetchSession } = useUserSession()
const { notify } = useAppNotify()

// Destino al que volver tras autenticarse; lo pone el middleware al
// interceptar una visita a /admin sin sesión.
const redirectTarget = safeRedirect(route.query.redirect)

// Bloqueo por rate limit (429): el botón se desactiva y el aviso cuenta atrás en vivo,
// en vez de un mensaje fijo que se queda desfasado y obliga a adivinar cuándo reintentar.
// 'rate' = demasiados intentos; 'down' = el servidor no puede atender (503). Misma cuenta atrás,
// distinto motivo: al usuario se le da la causa en términos genéricos, sin detalles internos.
const lockedFor = ref(0)
const lockKind = ref<'rate' | 'down'>('rate')
let lockTimer: ReturnType<typeof setInterval> | undefined

function startLock(seconds: number, kind: 'rate' | 'down' = 'rate') {
  lockKind.value = kind
  lockedFor.value = seconds
  clearInterval(lockTimer)
  lockTimer = setInterval(() => {
    lockedFor.value -= 1
    if (lockedFor.value <= 0) {
      clearInterval(lockTimer)
      formError.value = ''
    }
  }, 1000)
}

onBeforeUnmount(() => clearInterval(lockTimer))

// "¿Olvidaste tu contraseña?" lleva el email ya escrito a /recuperar. UAuthForm guarda el
// estado por dentro, así que se lee del campo en el momento del clic.
function goRecover() {
  const email = document.querySelector<HTMLInputElement>('input[name="email"]')?.value.trim()
  return navigateTo({ path: localePath('/recuperar'), query: email ? { email } : {} })
}

const fields: AuthFormField[] = [
  {
    name: 'email',
    type: 'email',
    label: t('auth.email'),
    placeholder: t('auth.emailPh'),
    required: true,
    autocomplete: 'username'
  },
  {
    name: 'password',
    type: 'password',
    label: t('auth.password'),
    placeholder: t('auth.passwordPh'),
    required: true,
    autocomplete: 'current-password'
  }
]

const schema = z.object({
  email: z.email(t('auth.errEmail')),
  password: z.string(t('auth.errPasswordRequired')).min(1, t('auth.errPasswordRequired'))
})
type Schema = z.output<typeof schema>

const formError = ref('')

async function onSubmit(event: FormSubmitEvent<Schema>) {
  formError.value = ''

  try {
    const result = await auth.login(event.data.email, event.data.password)

    // 202: el segundo factor está activo; todavía no hay sesión. Se arrastra
    // el destino para volver a él una vez verificado el código.
    if ('challengeId' in result) {
      await navigateTo({
        path: localePath('/verificar'),
        query: { challenge: result.challengeId, method: result.method, redirect: redirectTarget }
      })
      return
    }

    await fetchSession()
    notify(t('auth.login.signedIn', { email: result.user.email }))

    await navigateTo(redirectTarget)
  } catch (error) {
    const problem = (error as ApiError).problem
    // El detail de Spring viene en español: se traduce por código de estado.
    const left = problem?.remainingAttempts
    if (problem?.status === 401) {
      formError.value = left === undefined
        ? t('auth.login.invalid')
        : left > 0
          ? t('auth.login.attemptsLeft', { n: left }, left)
          : t('auth.login.locked')
    } else if (problem?.status === 429 && problem.retryAfter) {
      startLock(problem.retryAfter)
    } else if (problem?.status === 503) {
      // Spring manda Retry-After: 5; si no llegara, se usa el mismo valor.
      startLock(problem.retryAfter ?? 5, 'down')
    } else {
      formError.value = t('auth.login.failed')
    }
  }
}
</script>

<template>
  <UPageCard class="w-full max-w-md">
    <UAuthForm
      :schema="schema"
      :fields="fields"
      :title="t('auth.login.title')"
      :description="t('auth.login.description')"
      icon="i-lucide-shield-check"
      :submit="{ label: t('auth.login.submit'), block: true, disabled: lockedFor > 0 }"
      loading-auto
      @submit="onSubmit"
    >
      <template #password-hint>
        <ULink
          :to="localePath('/recuperar')"
          class="text-primary font-medium"
          tabindex="-1"
          @click.prevent="goRecover"
        >
          {{ t('auth.login.forgot') }}
        </ULink>
      </template>

      <template #validation>
        <UAlert
          v-if="lockedFor > 0 || formError"
          color="error"
          variant="subtle"
          :icon="lockedFor > 0 ? (lockKind === 'down' ? 'i-lucide-cloud-off' : 'i-lucide-lock') : 'i-lucide-circle-x'"
          :title="lockedFor > 0
            ? t(lockKind === 'down' ? 'auth.unavailableWait' : 'auth.tooMany', { wait: waitLabel(lockedFor) })
            : formError"
          role="alert"
        />
      </template>

      <template #footer>
        <ULink
          :to="localePath('/')"
          class="text-primary inline-flex items-center gap-1.5 font-medium"
        >
          <UIcon
            name="i-lucide-arrow-left"
            class="size-4"
            aria-hidden="true"
          />
          {{ t('auth.backToPortfolio') }}
        </ULink>
      </template>
    </UAuthForm>
  </UPageCard>
</template>
