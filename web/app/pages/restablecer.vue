<script setup lang="ts">
// ======================================================================
// RESTABLECER CONTRASEÑA (confirmación)
//
// El enlace del correo solo trae `?token=...`, pero el endpoint exige también
// el email, así que el formulario lo pide. Si falta el token, el enlace es
// inválido y no tiene sentido pintar el formulario.
//
// Al confirmar (204), Spring revoca todas las sesiones: se avisa en la
// descripción para que el cierre de sesión no pille por sorpresa, y se vuelve
// al login.
// ======================================================================
import * as z from 'zod'
import type { AuthFormField, FormSubmitEvent } from '@nuxt/ui'
import type { ApiError } from '~/composables/useApi'

// /reset-password es la ruta que llevaban los enlaces del correo (APP_FRONT_RESET_URL mal configurada).
definePageMeta({ layout: 'auth', alias: ['/reset-password'] })
const { t } = useI18n()
const localePath = useLocalePath()
useSeoMeta({ title: t('auth.reset.seoTitle'), robots: 'noindex' })

const route = useRoute()
const auth = useAuthApi()
const { notify } = useAppNotify()

const token = computed(() => (typeof route.query.token === 'string' ? route.query.token : ''))
// El contrato solo garantiza el token, pero si algún día el correo añade el
// email al enlace, se aprovecha para no obligar a teclearlo de nuevo.
const emailFromLink = typeof route.query.email === 'string' ? route.query.email : ''

const fields: AuthFormField[] = [
  {
    name: 'email',
    type: 'email',
    label: t('auth.email'),
    placeholder: t('auth.emailPh'),
    required: true,
    autocomplete: 'username',
    autofocus: true,
    defaultValue: emailFromLink
  },
  {
    name: 'password',
    type: 'password',
    label: t('auth.reset.newPassword'),
    hint: t('auth.reset.hint'),
    placeholder: t('auth.passwordPh'),
    required: true,
    autocomplete: 'new-password'
  },
  {
    name: 'passwordConfirmation',
    type: 'password',
    label: t('auth.reset.repeat'),
    placeholder: t('auth.passwordPh'),
    required: true,
    autocomplete: 'new-password'
  }
]

const schema = z.object({
  email: z.email(t('auth.errEmail')),
  password: z.string(t('auth.errPasswordRequired')).min(8, t('auth.reset.errMin')),
  passwordConfirmation: z.string(t('auth.reset.errRepeat')).min(1, t('auth.reset.errRepeat'))
}).refine(data => data.password === data.passwordConfirmation, {
  message: t('auth.reset.errMatch'),
  path: ['passwordConfirmation']
})
type Schema = z.output<typeof schema>

const formError = ref('')
// 401: el token ya se usó o caducó; reintentar con él no sirve, hay que pedir otro enlace.
const tokenInvalid = ref(false)

async function onSubmit(event: FormSubmitEvent<Schema>) {
  formError.value = ''
  tokenInvalid.value = false

  try {
    await auth.confirmPasswordReset(event.data.email, token.value, event.data.password)
    notify(t('auth.reset.done'))
    await navigateTo(localePath('/login'))
  } catch (error) {
    const status = (error as ApiError).problem?.status
    tokenInvalid.value = status === 401
    formError.value = status === 401
      ? t('auth.reset.invalidToken')
      : status === 503
        ? t('auth.unavailable')
        : t('auth.reset.failed')
  }
}
</script>

<template>
  <UPageCard class="w-full max-w-md">
    <div
      v-if="!token"
      class="flex flex-col gap-4"
    >
      <UAlert
        color="error"
        variant="subtle"
        icon="i-lucide-link-2-off"
        :title="t('auth.reset.invalidTitle')"
        :description="t('auth.reset.invalidText')"
        role="alert"
      />
      <UButton
        :to="localePath('/recuperar')"
        :label="t('auth.reset.request')"
        icon="i-lucide-mail"
        block
      />
    </div>

    <UAuthForm
      v-else
      :schema="schema"
      :fields="fields"
      :title="t('auth.reset.title')"
      :description="t('auth.reset.description')"
      icon="i-lucide-key-round"
      :submit="{ label: t('auth.reset.submit'), block: true }"
      loading-auto
      @submit="onSubmit"
    >
      <template #validation>
        <UAlert
          v-if="formError"
          color="error"
          variant="subtle"
          icon="i-lucide-circle-x"
          :title="formError"
          role="alert"
        />
        <UButton
          v-if="tokenInvalid"
          :to="localePath('/recuperar')"
          :label="t('auth.reset.request')"
          icon="i-lucide-mail"
          color="neutral"
          variant="subtle"
          block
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
