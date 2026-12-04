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
const redirectTarget = typeof route.query.redirect === 'string' ? route.query.redirect : '/admin'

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
        query: { challenge: result.challengeId, redirect: redirectTarget }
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
      formError.value = t('auth.tooMany', { wait: waitLabel(problem.retryAfter) })
    } else if (problem?.status === 503) {
      formError.value = t('auth.unavailable')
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
      :submit="{ label: t('auth.login.submit'), block: true }"
      loading-auto
      @submit="onSubmit"
    >
      <template #password-hint>
        <ULink
          :to="localePath('/recuperar')"
          class="text-primary font-medium"
          tabindex="-1"
        >
          {{ t('auth.login.forgot') }}
        </ULink>
      </template>

      <template #validation>
        <UAlert
          v-if="formError"
          color="error"
          variant="subtle"
          icon="i-lucide-circle-x"
          :title="formError"
        />
      </template>

      <template #footer>
        <ULink
          :to="localePath('/')"
          class="text-primary font-medium"
        >
          {{ t('auth.backToPortfolio') }}
        </ULink>
      </template>
    </UAuthForm>
  </UPageCard>
</template>
