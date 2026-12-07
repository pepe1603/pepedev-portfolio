<script setup lang="ts">
// ======================================================================
// AJUSTES
//
// Tres bloques, todos sobre la propia cuenta del admin:
//
//   1. Segundo factor (OTP): interruptor que lee GET /admin/otp y escribe
//      PATCH /admin/otp. El GET se añadió a la API justo para esto: antes
//      la preferencia solo se podía escribir. OJO: es la preferencia del
//      usuario. `available` (flag global + remitente de correo) viene en el
//      mismo GET: si es false no se puede activar; desactivar pide la contraseña.
//
//   2. Sesiones: GET /api/auth/sessions lista las activas y se puede
//      revocar una, revocar todas menos la actual, o cerrar todas (que
//      incluye la de este navegador y deja la sesión local limpia).
//
//   3. Contraseña: envía el correo de recuperación a la propia cuenta con
//      POST /api/auth/reset/request. Spring responde 202 siempre, así que
//      el mensaje es el mismo exista o no el correo.
//
// Todo pasa por el BFF: el navegador solo conoce la cookie sellada. La
// lista de sesiones sale de Nuxt (/api/auth/...) y el OTP del proxy
// (/api/admin/...), que ya reenvía el PATCH y ahora también el GET.
// ======================================================================
import { toApiError, unwrapApiError } from '~/composables/useApi'
import type { TableColumn } from '@nuxt/ui'
import type { AuthSession } from '#shared/types/auth'

definePageMeta({ layout: 'dashboard' })
useSeoMeta({ title: 'Ajustes · Admin' })

const api = useAdminApi()
const authApi = useAuthApi()
const { notify } = useAppNotify()
const { user, fetch: fetchSession } = useUserSession()

// El email de la propia cuenta, para mandarle el correo de recuperación.
// Va por el BFF /api/auth/me (claim de la cookie), no por Spring.
const ownEmail = computed(() => user.value?.email ?? '')

// ---------------------------------------------------------------------------
// OTP
//
// El $fetch de Nuxt no reenvía cookies durante el SSR, así que estas
// llamadas van solo en cliente (server: false), igual que el resto del
// panel. El PATCH responde 204 sin cuerpo: no se puede leer el valor de
// vuelta, se fija el optimista y se confirma releyendo.
// ---------------------------------------------------------------------------
const {
  data: otp,
  status: otpStatus,
  error: otpError,
  refresh: refreshOtp
} = await useAsyncData(
  'admin-otp',
  () => api.get<{ enabled: boolean, available: boolean }>('/otp'),
  { server: false }
)

const otpEnabled = ref(false)
const otpSaving = ref(false)

// Se copia el valor cargado al ref editable. Un watch (no un computed con
// setter) porque al guardar hay que poder revertir si la API rechaza.
watch(otp, (value) => {
  if (value) {
    otpEnabled.value = value.enabled
  }
}, { immediate: true })

const otpLoadError = computed(() => unwrapApiError(otpError.value))
const otpLoadErrorMessage = computed(
  () => otpLoadError.value?.problem.detail ?? otpLoadError.value?.message ?? 'No se pudo conectar con el servidor'
)

// El servidor solo permite activarlo si puede enviar códigos (flag + remitente).
// Apagarlo siempre se permite, para no dejar un switch atascado en "on".
const otpAvailable = computed(() => otp.value?.available ?? false)

// Etiqueta de estado: lo que de verdad ocurre al entrar, no solo la preferencia.
const otpBadge = computed<{ label: string, color: 'success' | 'warning' | 'neutral' }>(() => {
  if (otpEnabled.value && otpAvailable.value) return { label: 'Activo', color: 'success' }
  if (otpEnabled.value) return { label: 'Activo, sin envío', color: 'warning' }
  return { label: 'Desactivado', color: 'neutral' }
})

const otpPasswordOpen = ref(false)
const otpPassword = ref('')

// Activar guarda directo; desactivar pide antes la contraseña (el servidor la exige).
function toggleOtp(next: boolean) {
  if (next) {
    return saveOtp(true)
  }
  otpPassword.value = ''
  otpPasswordOpen.value = true
}

async function saveOtp(next: boolean, currentPassword?: string) {
  const previous = !next
  otpSaving.value = true
  try {
    await api.patch('/otp', { enabled: next, currentPassword })
    otpEnabled.value = next
    otpPasswordOpen.value = false
    notify(next ? 'Segundo factor activado' : 'Segundo factor desactivado', 'success')
  } catch (error) {
    otpEnabled.value = previous
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    otpSaving.value = false
  }
}

// ---------------------------------------------------------------------------
// TOTP (app autenticadora + códigos de recuperación)
//
// Alta en dos pasos: contraseña -> el servidor da un secreto pendiente; código de
// la app -> se activa y devuelve los códigos de recuperación, que solo se ven una vez.
// ---------------------------------------------------------------------------
const {
  data: totp,
  status: totpStatus,
  error: totpError,
  refresh: refreshTotp
} = await useAsyncData(
  'admin-totp',
  () => api.get<{ enabled: boolean, recoveryCodesLeft: number }>('/totp'),
  { server: false }
)

const helpOpen = ref(false)

type TotpDialog = 'setup' | 'disable' | 'regenerate' | 'codes'
const totpDialog = ref<TotpDialog | null>(null)
const totpPassword = ref('')
const totpCode = ref('')
const totpSetup = ref<{ secret: string, otpauthUri: string } | null>(null)
const recoveryCodes = ref<string[]>([])
const totpBusy = ref(false)
const totpFormError = ref('')

function openTotp(dialog: TotpDialog) {
  totpPassword.value = ''
  totpCode.value = ''
  totpFormError.value = ''
  totpSetup.value = null
  totpDialog.value = dialog
}

/** Ejecuta una llamada del TOTP mostrando el error del servidor dentro del modal. */
async function totpRun<T>(call: () => Promise<T>): Promise<T | undefined> {
  totpBusy.value = true
  totpFormError.value = ''
  try {
    return await call()
  } catch (error) {
    const apiError = toApiError(error)
    totpFormError.value = apiError.problem.detail || apiError.message
    return undefined
  } finally {
    totpBusy.value = false
  }
}

async function startTotpSetup() {
  const result = await totpRun(() => api.post<{ secret: string, otpauthUri: string }>(
    '/totp/setup', { currentPassword: totpPassword.value }))
  if (result) {
    totpSetup.value = result
    totpPassword.value = ''
  }
}

function showRecoveryCodes(codes: string[]) {
  recoveryCodes.value = codes
  totpDialog.value = 'codes'
  refreshTotp()
}

async function confirmTotp() {
  const result = await totpRun(() => api.post<{ codes: string[] }>('/totp/enable', { code: totpCode.value.trim() }))
  if (result) {
    notify('Segundo factor con app activado', 'success')
    showRecoveryCodes(result.codes)
  }
}

async function regenerateCodes() {
  const result = await totpRun(() => api.post<{ codes: string[] }>(
    '/totp/recovery-codes', { currentPassword: totpPassword.value }))
  if (result) {
    showRecoveryCodes(result.codes)
  }
}

async function disableTotp() {
  const done = await totpRun(() => api.post('/totp/disable', { currentPassword: totpPassword.value }).then(() => true))
  if (done) {
    totpDialog.value = null
    notify('Segundo factor con app desactivado', 'success')
    refreshTotp()
  }
}

async function copyCodes() {
  try {
    await navigator.clipboard.writeText(recoveryCodes.value.join('\n'))
    notify('Códigos copiados', 'success')
  } catch {
    notify('No se pudo copiar; cópialos a mano', 'error')
  }
}

function downloadCodes() {
  const url = URL.createObjectURL(new Blob([recoveryCodes.value.join('\n') + '\n'], { type: 'text/plain' }))
  const link = document.createElement('a')
  link.href = url
  link.download = 'codigos-recuperacion.txt'
  link.click()
  URL.revokeObjectURL(url)
}

// ---------------------------------------------------------------------------
// SESIONES
// ---------------------------------------------------------------------------
const {
  data: sessions,
  status: sessionsStatus,
  error: sessionsError,
  refresh: refreshSessions
} = await useAsyncData(
  'admin-sessions',
  () => authApi.sessions(),
  { server: false }
)

const sessionCount = computed(() => sessions.value?.length ?? 0)
const otherSessionCount = computed(() => (sessions.value ?? []).filter(s => !s.current).length)

const sessionsLoadError = computed(() => unwrapApiError(sessionsError.value))
const sessionsLoadErrorMessage = computed(
  () => sessionsLoadError.value?.problem.detail ?? sessionsLoadError.value?.message ?? 'No se pudo conectar con el servidor'
)

const sessionColumns: TableColumn<AuthSession>[] = [
  { accessorKey: 'userAgent', header: 'Dispositivo' },
  { accessorKey: 'ipAddress', header: 'IP' },
  { accessorKey: 'lastSeenAt', header: 'Última actividad' },
  { accessorKey: 'expiresAt', header: 'Caduca' },
  { id: 'actions', header: '' }
]

// El user agent puede venir null o muy largo. Se etiqueta de forma legible
// sin fingir que se parsea: solo se recorta para no romper la tabla.
function deviceLabel(userAgent: string | null): string {
  if (!userAgent) {
    return 'Desconocido'
  }
  return userAgent.length > 48 ? `${userAgent.slice(0, 45)}…` : userAgent
}

// Estado de las acciones (revocar una, revocar otras, cerrar todas). Un
// único flag para que no se puedan lanzar dos a la vez.
const sessionAction = ref<'revoke' | 'others' | 'all' | null>(null)
const revokeTarget = ref<AuthSession | null>(null)
const revokeOpen = ref(false)
const othersOpen = ref(false)
const logoutAllOpen = ref(false)

function askRevoke(session: AuthSession) {
  revokeTarget.value = session
  revokeOpen.value = true
}

async function confirmRevoke() {
  const target = revokeTarget.value
  if (!target) {
    return
  }
  sessionAction.value = 'revoke'
  try {
    await authApi.revokeSession(target.id)
    notify('Sesión cerrada', 'success')
    revokeOpen.value = false
    await refreshSessions()
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    sessionAction.value = null
  }
}

async function confirmRevokeOthers() {
  sessionAction.value = 'others'
  try {
    await authApi.revokeOtherSessions()
    notify('Se cerraron las demás sesiones', 'success')
    othersOpen.value = false
    await refreshSessions()
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    sessionAction.value = null
  }
}

async function confirmLogoutAll() {
  sessionAction.value = 'all'
  try {
    // Cierra TODAS, incluida la actual: el BFF limpia la cookie sellada,
    // así que después hay que salir al login. El middleware lo hará solo al
    // navegar, pero se fuerza aquí para no quedarse en una página muerta.
    await authApi.logoutAll()
    notify('Se cerraron todas las sesiones', 'success')
    await navigateTo('/login')
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
    sessionAction.value = null
  }
}

// ---------------------------------------------------------------------------
// CUENTA: cambiar contraseña y email
//
// APP_ADMIN_EMAIL y APP_ADMIN_SECRET del .env solo siembran la cuenta la primera
// vez; después se cambian aquí. Los errores de la API vienen como 400/409/429,
// nunca 401 (useAdminApi lo leería como "sesión caducada").
// ---------------------------------------------------------------------------
const passwordOpen = ref(false)
const passwordSaving = ref(false)
const passwordForm = reactive({ current: '', next: '', repeat: '' })
const passwordMismatch = computed(() => passwordForm.repeat !== '' && passwordForm.next !== passwordForm.repeat)
const passwordValid = computed(() =>
  !!passwordForm.current
  && passwordForm.next.length >= 8
  && passwordForm.next.length <= 72
  && passwordForm.next === passwordForm.repeat
)

function openPassword() {
  Object.assign(passwordForm, { current: '', next: '', repeat: '' })
  passwordOpen.value = true
}

async function savePassword() {
  if (!passwordValid.value || passwordSaving.value) return
  passwordSaving.value = true
  try {
    await api.patch('/account/password', {
      currentPassword: passwordForm.current,
      newPassword: passwordForm.next
    })
    passwordOpen.value = false
    notify('Contraseña cambiada. Se han cerrado las demás sesiones.', 'success')
    await refreshSessions()
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    passwordSaving.value = false
  }
}

const emailOpen = ref(false)
const emailStep = ref<'form' | 'code'>('form')
const emailSaving = ref(false)
const emailForm = reactive({ newEmail: '', password: '', code: '' })
const emailChallenge = ref('')
const emailFormValid = computed(() => /^\S+@\S+\.\S+$/.test(emailForm.newEmail.trim()) && !!emailForm.password)

function openEmail() {
  Object.assign(emailForm, { newEmail: '', password: '', code: '' })
  emailChallenge.value = ''
  emailStep.value = 'form'
  emailOpen.value = true
}

async function requestEmailCode() {
  if (!emailFormValid.value || emailSaving.value) return
  emailSaving.value = true
  try {
    const result = await api.post<{ challengeId: string }>('/account/email/request', {
      currentPassword: emailForm.password,
      newEmail: emailForm.newEmail.trim()
    })
    emailChallenge.value = result.challengeId
    emailStep.value = 'code'
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    emailSaving.value = false
  }
}

async function confirmEmail() {
  if (emailForm.code.trim().length < 6 || emailSaving.value) return
  emailSaving.value = true
  try {
    await api.post('/account/email/confirm', {
      challengeId: emailChallenge.value,
      code: emailForm.code.trim()
    })
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
    emailSaving.value = false
    return
  }
  // El email cambió y la API cerró TODAS las sesiones (el token lleva el email):
  // se limpia la sesión local y se vuelve a entrar con el email nuevo.
  emailOpen.value = false
  await authApi.logout().catch(() => undefined)
  await fetchSession()
  notify('Email cambiado. Entra de nuevo con el email nuevo.', 'success')
  await navigateTo('/login')
}

// ---------------------------------------------------------------------------
// CONTRASEÑA
//
// Solo se pide el correo, que es el de la propia cuenta. El envío es un
// POST /api/auth/reset/request; Spring responde 202 siempre.
// ---------------------------------------------------------------------------
const resetSending = ref(false)
const resetSent = ref(false)

async function sendResetEmail() {
  if (!ownEmail.value) {
    return
  }
  resetSending.value = true
  try {
    await authApi.requestPasswordReset(ownEmail.value)
    resetSent.value = true
    notify('Correo de recuperación enviado', 'success')
  } catch (error) {
    const apiError = toApiError(error)
    notify(apiError.problem.detail || apiError.message, 'error')
  } finally {
    resetSending.value = false
  }
}
</script>

<template>
  <UDashboardPanel id="admin-ajustes">
    <template #header>
      <UDashboardNavbar title="Ajustes">
        <template #leading>
          <UDashboardSidebarCollapse />
        </template>

        <template #right>
          <ColorModeToggle />
        </template>
      </UDashboardNavbar>
    </template>

    <template #body>
      <div class="flex max-w-4xl flex-col gap-6">
        <!-- ============================ SEGURIDAD ============================ -->
        <section class="flex flex-col gap-3">
          <div class="flex flex-wrap items-start justify-between gap-2">
            <div>
              <h2 class="font-semibold text-highlighted">
                Seguridad
              </h2>
              <p class="text-muted text-sm">
                Opciones de acceso para la cuenta
                <span class="font-medium text-highlighted">{{ ownEmail }}</span>.
              </p>
            </div>
            <UButton
              label="Guía del segundo factor"
              icon="i-lucide-circle-help"
              color="neutral"
              variant="soft"
              @click="helpOpen = true"
            />
          </div>

          <UAlert
            color="warning"
            variant="subtle"
            icon="i-lucide-triangle-alert"
            title="Importante antes de activar el segundo factor"
          >
            <template #description>
              <ul class="mt-1 list-disc space-y-1 ps-4">
                <li>Los <strong>códigos de recuperación</strong> se muestran una sola vez. Sin ellos y sin el móvil no hay forma de entrar desde el panel.</li>
                <li>Si te quedas fuera, hay que desactivarlo en la base de datos (<code>users.totp_enabled = false</code>).</li>
                <li>Cambiar <code>APP_AUTH_TOTP_KEY</code> (o <code>APP_JWT_SECRET</code> si no la defines) invalida el secreto guardado: hay que reactivarlo.</li>
                <li>Cambiar el email de la cuenta cierra todas las sesiones; cambiar la contraseña, solo las demás.</li>
              </ul>
            </template>
          </UAlert>

          <!-- Segundo factor con app autenticadora (recomendado) -->
          <UCard>
            <div
              v-if="totpStatus === 'pending'"
              class="flex items-center gap-2 text-sm text-muted"
            >
              <UIcon
                name="i-lucide-loader-circle"
                class="size-4 animate-spin"
              />
              Cargando…
            </div>

            <UAlert
              v-else-if="totpError"
              color="error"
              variant="subtle"
              icon="i-lucide-circle-alert"
              title="No se pudo cargar el estado de la app autenticadora"
            />

            <div
              v-else
              class="flex flex-col gap-4"
            >
              <div class="flex flex-wrap items-start justify-between gap-3">
                <div class="min-w-0">
                  <div class="flex flex-wrap items-center gap-2">
                    <h3 class="font-medium text-highlighted">
                      App autenticadora (TOTP)
                    </h3>
                    <UBadge
                      :color="totp?.enabled ? 'success' : 'neutral'"
                      variant="subtle"
                    >
                      {{ totp?.enabled ? 'Activo' : 'Desactivado' }}
                    </UBadge>
                    <UBadge
                      color="primary"
                      variant="subtle"
                    >
                      Recomendado
                    </UBadge>
                  </div>
                  <p class="text-muted mt-1 text-sm">
                    Un código de 6 dígitos que genera tu móvil (Google Authenticator, Aegis, 1Password…). No depende
                    del correo, así que no te quedas fuera si el SMTP falla.
                  </p>
                </div>
                <div class="flex flex-wrap gap-2">
                  <UButton
                    v-if="!totp?.enabled"
                    label="Activar"
                    icon="i-lucide-smartphone"
                    @click="openTotp('setup')"
                  />
                  <template v-else>
                    <UButton
                      label="Códigos de recuperación"
                      icon="i-lucide-key-round"
                      color="neutral"
                      variant="soft"
                      @click="openTotp('regenerate')"
                    />
                    <UButton
                      label="Desactivar"
                      color="error"
                      variant="soft"
                      @click="openTotp('disable')"
                    />
                  </template>
                </div>
              </div>

              <UAlert
                v-if="totp?.enabled"
                :color="totp.recoveryCodesLeft <= 2 ? 'warning' : 'info'"
                variant="subtle"
                icon="i-lucide-shield-check"
                :title="`Te quedan ${totp.recoveryCodesLeft} códigos de recuperación`"
              >
                <template #description>
                  <ul class="mt-1 list-disc space-y-1 ps-4">
                    <li>Con el TOTP activo, el login pide la app y el código por correo deja de usarse.</li>
                    <li>Cada código de recuperación vale una sola vez. Si pierdes el móvil, entra con uno y genera otros nuevos.</li>
                    <li>Guárdalos fuera de este equipo (gestor de contraseñas o papel).</li>
                  </ul>
                </template>
              </UAlert>
              <UAlert
                v-else
                color="info"
                variant="subtle"
                icon="i-lucide-info"
                title="Qué necesitas"
                description="Una app autenticadora en el móvil y tu contraseña actual. Al activarlo verás 10 códigos de recuperación: guárdalos antes de cerrar."
              />
            </div>
          </UCard>

          <UCard>
            <!-- Cargando el estado de OTP -->
            <div
              v-if="otpStatus === 'pending'"
              class="flex items-center justify-between"
              aria-hidden="true"
            >
              <USkeleton class="h-5 w-48" />
              <USkeleton class="h-6 w-11 rounded-full" />
            </div>

            <!-- Error al leer el estado -->
            <div
              v-else-if="otpError"
              class="flex flex-col items-start gap-3"
            >
              <div>
                <p class="font-medium text-highlighted">
                  No se pudo leer el estado del segundo factor
                </p>
                <p class="text-muted text-sm">
                  {{ otpLoadErrorMessage }}
                </p>
              </div>
              <UButton
                label="Reintentar"
                icon="i-lucide-refresh-cw"
                color="neutral"
                variant="soft"
                @click="refreshOtp()"
              />
            </div>

            <!-- Interruptor de OTP -->
            <div
              v-else
              class="flex flex-col gap-4"
            >
              <div class="flex items-start justify-between gap-4">
                <div class="flex min-w-0 flex-col gap-1">
                  <div class="flex flex-wrap items-center gap-2">
                    <p class="font-medium text-highlighted">
                      Segundo factor por email
                    </p>
                    <UBadge
                      :color="otpBadge.color"
                      variant="subtle"
                      size="sm"
                    >
                      {{ otpBadge.label }}
                    </UBadge>
                  </div>
                  <p class="text-muted text-sm">
                    Al iniciar sesión, además de la contraseña se pide un código de 6 dígitos que se envía a
                    <span class="break-all font-medium text-highlighted">{{ ownEmail }}</span>.
                  </p>
                </div>
                <USwitch
                  :model-value="otpEnabled"
                  :loading="otpSaving"
                  :disabled="otpSaving || (!otpAvailable && !otpEnabled)"
                  aria-label="Activar segundo factor por email"
                  @update:model-value="toggleOtp"
                />
              </div>

              <!-- Preferencia activa pero sin envío: el interruptor miente si no se avisa. -->
              <UAlert
                v-if="otpEnabled && !otpAvailable"
                color="warning"
                variant="subtle"
                icon="i-lucide-triangle-alert"
                title="Ahora mismo se entra solo con la contraseña"
                description="Tienes el segundo factor activado, pero el servidor no puede enviar códigos (APP_AUTH_OTP_ENABLED apagado o APP_CONTACT_FROM_EMAIL vacío), así que el login no lo pide. Volverá a pedirse cuando se restablezca el envío."
              />

              <!-- No se puede activar: se dice qué falta, no solo que no se puede. -->
              <UAlert
                v-else-if="!otpEnabled && !otpAvailable"
                color="neutral"
                variant="subtle"
                icon="i-lucide-info"
                title="No se puede activar todavía"
                description="Faltan dos cosas en la configuración de la API: APP_AUTH_OTP_ENABLED=true y un remitente en APP_CONTACT_FROM_EMAIL (con el SMTP configurado). Cámbialas y reinicia la API."
              />

              <!-- Antes de activar: el riesgo real es quedarse fuera. -->
              <UAlert
                v-else-if="!otpEnabled"
                color="warning"
                variant="subtle"
                icon="i-lucide-triangle-alert"
                title="Antes de activarlo, comprueba que recibes el correo"
              >
                <template #description>
                  <ul class="mt-1 list-disc space-y-1 ps-4">
                    <li>
                      El código va a <strong>{{ ownEmail }}</strong>. Si no puedes leer ese buzón, no podrás entrar.
                    </li>
                    <li>
                      La API solo registra en su log los fallos de envío: si el SMTP falla, el login seguirá
                      pidiendo un código que no llega.
                    </li>
                    <li>
                      Mantén esta sesión abierta mientras lo pruebas, en otra ventana privada, para poder
                      desactivarlo si algo falla.
                    </li>
                  </ul>
                </template>
              </UAlert>

              <!-- Activo y funcionando: cómo es el flujo y qué hacer si falla. -->
              <UAlert
                v-else
                color="info"
                variant="subtle"
                icon="i-lucide-shield-check"
                title="Así funciona el acceso con código"
              >
                <template #description>
                  <ul class="mt-1 list-disc space-y-1 ps-4">
                    <li>El código caduca a los 5 minutos y se pueden hacer 5 intentos; después hay que empezar el login otra vez.</li>
                    <li>«Reenviar» se puede pedir cada 30 segundos y anula el código anterior; no alarga los 5 minutos.</li>
                    <li>Desactivarlo desde aquí pide tu contraseña.</li>
                    <li>
                      <strong>Si dejas de recibir códigos y no puedes entrar:</strong> pon
                      <code>APP_AUTH_OTP_ENABLED=false</code> en la API y reiníciala. El login volverá a pedir solo la
                      contraseña.
                    </li>
                  </ul>
                </template>
              </UAlert>
            </div>
          </UCard>
        </section>

        <!-- ============================ SESIONES ============================ -->
        <section class="flex flex-col gap-3">
          <div class="flex flex-wrap items-end justify-between gap-3">
            <div>
              <h2 class="font-semibold text-highlighted">
                Sesiones activas
              </h2>
              <p class="text-muted text-sm">
                Dispositivos con la sesión abierta. Cierra las que no reconozcas.
              </p>
            </div>

            <div class="flex flex-wrap gap-2">
              <UButton
                v-if="otherSessionCount > 0"
                label="Cerrar las demás"
                icon="i-lucide-log-out"
                color="neutral"
                variant="soft"
                :disabled="sessionAction !== null"
                @click="othersOpen = true"
              />
              <UButton
                v-if="sessionCount > 0"
                label="Cerrar todas"
                icon="i-lucide-shield-off"
                color="error"
                variant="soft"
                :disabled="sessionAction !== null"
                @click="logoutAllOpen = true"
              />
            </div>
          </div>

          <!-- Cargando sesiones -->
          <div
            v-if="sessionsStatus === 'pending'"
            class="space-y-2"
            aria-hidden="true"
          >
            <USkeleton
              v-for="i in 3"
              :key="i"
              class="h-12 w-full"
            />
          </div>

          <!-- Error al cargar sesiones -->
          <UCard
            v-else-if="sessionsError"
            variant="subtle"
          >
            <div class="flex flex-col items-start gap-3">
              <div>
                <p class="font-medium text-highlighted">
                  No se pudieron cargar las sesiones
                </p>
                <p class="text-muted text-sm">
                  {{ sessionsLoadErrorMessage }}
                </p>
              </div>
              <UButton
                label="Reintentar"
                icon="i-lucide-refresh-cw"
                color="neutral"
                variant="soft"
                @click="refreshSessions()"
              />
            </div>
          </UCard>

          <!-- Sin sesiones -->
          <UCard
            v-else-if="!sessions?.length"
            variant="subtle"
          >
            <p class="text-muted text-sm">
              No hay sesiones activas que mostrar.
            </p>
          </UCard>

          <div
            v-else
            class="flex flex-col gap-3"
          >
            <!-- Tarjetas en movil: la tabla tiene 5 columnas y no cabe en
                 una pantalla estrecha; con scroll horizontal el boton
                 Cerrar quedaba fuera. A partir de sm manda la tabla. -->
            <div class="flex flex-col gap-3 sm:hidden">
              <UCard
                v-for="session in sessions"
                :key="session.id"
                :class="session.current ? 'ring-2 ring-primary' : ''"
              >
                <div class="flex flex-col gap-2">
                  <div class="flex flex-wrap items-center gap-2">
                    <span class="font-medium text-highlighted">
                      {{ deviceLabel(session.userAgent) }}
                    </span>
                    <UBadge
                      v-if="session.current"
                      color="primary"
                      variant="soft"
                      size="sm"
                    >
                      Esta sesión
                    </UBadge>
                  </div>

                  <dl class="text-sm">
                    <div class="flex justify-between gap-3 py-0.5">
                      <dt class="text-muted">
                        IP
                      </dt>
                      <dd class="text-highlighted">
                        {{ session.ipAddress || '—' }}
                      </dd>
                    </div>
                    <div class="flex justify-between gap-3 py-0.5">
                      <dt class="text-muted">
                        Última actividad
                      </dt>
                      <dd class="text-highlighted">
                        {{ adminDate(session.lastSeenAt, { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }) }}
                      </dd>
                    </div>
                    <div class="flex justify-between gap-3 py-0.5">
                      <dt class="text-muted">
                        Caduca
                      </dt>
                      <dd class="text-highlighted">
                        {{ adminDate(session.expiresAt) }}
                      </dd>
                    </div>
                  </dl>
                </div>

                <template #footer>
                  <UButton
                    label="Cerrar"
                    icon="i-lucide-x"
                    color="error"
                    variant="soft"
                    size="sm"
                    block
                    :disabled="sessionAction !== null"
                    @click="askRevoke(session)"
                  />
                </template>
              </UCard>
            </div>

            <UTable
              class="hidden sm:block"
              :data="sessions"
              :columns="sessionColumns"
              aria-label="Sesiones activas"
            >
              <template #userAgent-cell="{ row }">
                <div class="flex items-center gap-2">
                  <span class="text-highlighted">
                    {{ deviceLabel(row.original.userAgent) }}
                  </span>
                  <UBadge
                    v-if="row.original.current"
                    color="primary"
                    variant="soft"
                    size="sm"
                  >
                    Esta sesión
                  </UBadge>
                </div>
              </template>

              <template #ipAddress-cell="{ row }">
                <span class="text-muted text-sm">
                  {{ row.original.ipAddress || '—' }}
                </span>
              </template>

              <template #lastSeenAt-cell="{ row }">
                <span class="text-muted text-sm">
                  {{ adminDate(row.original.lastSeenAt, { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }) }}
                </span>
              </template>

              <template #expiresAt-cell="{ row }">
                <span class="text-muted text-sm">
                  {{ adminDate(row.original.expiresAt) }}
                </span>
              </template>

              <template #actions-cell="{ row }">
                <div class="flex justify-end">
                  <UButton
                    label="Cerrar"
                    icon="i-lucide-x"
                    color="error"
                    variant="ghost"
                    size="xs"
                    :disabled="sessionAction !== null"
                    @click="askRevoke(row.original)"
                  />
                </div>
              </template>
            </UTable>
          </div>
        </section>

        <!-- ============================ CUENTA ============================ -->
        <section class="flex flex-col gap-3">
          <div>
            <h2 class="font-semibold text-highlighted">
              Cuenta
            </h2>
            <p class="text-muted text-sm">
              Email y contraseña de acceso al panel.
            </p>
          </div>

          <UAlert
            color="info"
            variant="subtle"
            icon="i-lucide-info"
            title="El .env solo crea la cuenta la primera vez"
            description="APP_ADMIN_EMAIL y APP_ADMIN_SECRET se usan únicamente cuando no hay ningún usuario. Cambiarlos después no tiene efecto: se cambian aquí."
          />

          <UCard>
            <div class="flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
              <div class="min-w-0">
                <p class="font-medium text-highlighted">
                  Email de acceso
                </p>
                <p class="text-muted text-sm">
                  <span class="break-all font-medium text-highlighted">{{ ownEmail }}</span>
                  · recibe el código del segundo factor y el correo de recuperación.
                </p>
              </div>
              <UButton
                label="Cambiar email"
                icon="i-lucide-at-sign"
                color="neutral"
                variant="soft"
                @click="openEmail"
              />
            </div>
          </UCard>

          <UCard>
            <div class="flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
              <div class="min-w-0">
                <p class="font-medium text-highlighted">
                  Contraseña
                </p>
                <p class="text-muted text-sm">
                  Al cambiarla se cierran las demás sesiones y se mantiene esta.
                </p>
              </div>
              <UButton
                label="Cambiar contraseña"
                icon="i-lucide-key-round"
                color="neutral"
                variant="soft"
                @click="openPassword"
              />
            </div>

            <template #footer>
              <div class="flex flex-col items-start justify-between gap-2 sm:flex-row sm:items-center">
                <p class="text-muted text-xs">
                  ¿No recuerdas la actual? Te enviamos un enlace a {{ ownEmail }} para elegir una nueva.
                </p>
                <UButton
                  label="Enviar enlace"
                  icon="i-lucide-mail"
                  color="neutral"
                  variant="ghost"
                  size="sm"
                  :loading="resetSending"
                  :disabled="!ownEmail || resetSending"
                  @click="sendResetEmail"
                />
              </div>
              <p
                v-if="resetSent"
                class="text-muted mt-2 text-xs"
              >
                Si el correo existe, recibirás el enlace en unos minutos. Revisa también la carpeta de spam.
              </p>
            </template>
          </UCard>
        </section>
      </div>

      <!-- ================= MODAL: cambiar contraseña ================= -->
      <UModal
        v-model:open="passwordOpen"
        title="Cambiar contraseña"
        :dismissible="!passwordSaving"
        :close="!passwordSaving"
      >
        <template #body>
          <form
            class="flex flex-col gap-4"
            @submit.prevent="savePassword"
          >
            <UFormField label="Contraseña actual">
              <UInput
                v-model="passwordForm.current"
                type="password"
                autocomplete="current-password"
                class="w-full"
              />
            </UFormField>
            <UFormField
              label="Contraseña nueva"
              description="Entre 8 y 72 caracteres."
              :error="passwordForm.next && passwordForm.next.length < 8 ? 'Mínimo 8 caracteres' : undefined"
            >
              <UInput
                v-model="passwordForm.next"
                type="password"
                autocomplete="new-password"
                class="w-full"
              />
            </UFormField>
            <UFormField
              label="Repite la contraseña nueva"
              :error="passwordMismatch ? 'No coincide' : undefined"
            >
              <UInput
                v-model="passwordForm.repeat"
                type="password"
                autocomplete="new-password"
                class="w-full"
              />
            </UFormField>
          </form>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="passwordSaving"
              @click="passwordOpen = false"
            />
            <UButton
              label="Cambiar contraseña"
              :loading="passwordSaving"
              :disabled="!passwordValid"
              @click="savePassword"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: cambiar email (2 pasos) ================= -->
      <UModal
        v-model:open="emailOpen"
        title="Cambiar email de acceso"
        :dismissible="!emailSaving"
        :close="!emailSaving"
      >
        <template #body>
          <form
            v-if="emailStep === 'form'"
            class="flex flex-col gap-4"
            @submit.prevent="requestEmailCode"
          >
            <UAlert
              color="warning"
              variant="subtle"
              icon="i-lucide-triangle-alert"
              title="Comprueba que controlas el email nuevo"
              description="Te enviaremos un código a esa dirección y el cambio no se aplica hasta confirmarlo. Al terminar se cierran todas las sesiones, también esta, y entrarás con el email nuevo."
            />
            <UFormField label="Email nuevo">
              <UInput
                v-model="emailForm.newEmail"
                type="email"
                autocomplete="email"
                class="w-full"
                placeholder="nuevo@dominio.com"
              />
            </UFormField>
            <UFormField label="Contraseña actual">
              <UInput
                v-model="emailForm.password"
                type="password"
                autocomplete="current-password"
                class="w-full"
              />
            </UFormField>
          </form>

          <form
            v-else
            class="flex flex-col gap-4"
            @submit.prevent="confirmEmail"
          >
            <p class="text-muted text-sm">
              Hemos enviado un código de 6 dígitos a
              <span class="break-all font-medium text-highlighted">{{ emailForm.newEmail.trim() }}</span>.
              Caduca en unos minutos.
            </p>
            <UFormField label="Código">
              <UInput
                v-model="emailForm.code"
                inputmode="numeric"
                autocomplete="one-time-code"
                maxlength="6"
                class="w-full"
                placeholder="123456"
              />
            </UFormField>
          </form>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              v-if="emailStep === 'code'"
              label="Volver"
              color="neutral"
              variant="ghost"
              :disabled="emailSaving"
              @click="emailStep = 'form'"
            />
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="emailSaving"
              @click="emailOpen = false"
            />
            <UButton
              v-if="emailStep === 'form'"
              label="Enviar código"
              icon="i-lucide-send"
              :loading="emailSaving"
              :disabled="!emailFormValid"
              @click="requestEmailCode"
            />
            <UButton
              v-else
              label="Confirmar y cerrar sesión"
              :loading="emailSaving"
              :disabled="emailForm.code.trim().length < 6"
              @click="confirmEmail"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: confirmar contraseña para desactivar el OTP ================= -->
      <UModal
        v-model:open="otpPasswordOpen"
        title="Desactivar segundo factor"
        :dismissible="!otpSaving"
        :close="!otpSaving"
      >
        <template #body>
          <UFormField label="Contraseña actual">
            <UInput
              v-model="otpPassword"
              type="password"
              autocomplete="current-password"
              class="w-full"
              @keydown.enter="otpPassword && saveOtp(false, otpPassword)"
            />
          </UFormField>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="otpSaving"
              @click="otpPasswordOpen = false"
            />
            <UButton
              label="Desactivar"
              color="error"
              :loading="otpSaving"
              :disabled="!otpPassword"
              @click="saveOtp(false, otpPassword)"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: guía del segundo factor ================= -->
      <UModal
        v-model:open="helpOpen"
        title="Guía del segundo factor"
        description="De principio a fin: activarlo, usarlo y recuperarte si algo falla."
        :ui="{ content: 'sm:max-w-2xl' }"
      >
        <template #body>
          <div class="flex flex-col gap-5 text-sm">
            <section>
              <h3 class="font-semibold text-highlighted">
                1. Qué es
              </h3>
              <p class="text-muted mt-1">
                Además de la contraseña, el login pide un código de 6 dígitos que genera tu móvil y cambia cada 30
                segundos. Aunque alguien robe tu contraseña, no puede entrar sin tu móvil.
              </p>
            </section>
            <section>
              <h3 class="font-semibold text-highlighted">
                2. Activarlo
              </h3>
              <ol class="text-muted mt-1 list-decimal space-y-1 ps-5">
                <li>Instala una app autenticadora (Google Authenticator, Aegis, 1Password, Authy…).</li>
                <li>Pulsa «Activar» en la tarjeta de la app e introduce tu contraseña.</li>
                <li>Escanea el QR (o escribe la clave a mano) y pon el código de 6 dígitos que muestra la app.</li>
                <li><strong>Guarda los 10 códigos de recuperación</strong> fuera de este equipo antes de cerrar la ventana.</li>
              </ol>
            </section>
            <section>
              <h3 class="font-semibold text-highlighted">
                3. Entrar a partir de ahora
              </h3>
              <p class="text-muted mt-1">
                Email y contraseña → pantalla de verificación → código de la app. Si no tienes el móvil, escribe un código
                de recuperación en el mismo campo; cada uno vale una vez.
              </p>
            </section>
            <section>
              <h3 class="font-semibold text-highlighted">
                4. Si algo falla
              </h3>
              <ul class="text-muted mt-1 list-disc space-y-1 ps-5">
                <li><strong>El código no vale:</strong> revisa que la hora del móvil sea automática.</li>
                <li><strong>Perdiste el móvil:</strong> entra con un código de recuperación, desactiva el TOTP y vuelve a activarlo en el móvil nuevo.</li>
                <li><strong>Te quedan pocos códigos:</strong> genera otros desde «Códigos de recuperación» (anulan los anteriores).</li>
                <li><strong>Sin móvil ni códigos:</strong> desactívalo en la base de datos con <code>UPDATE users SET totp_enabled = false</code> y entra solo con la contraseña.</li>
              </ul>
            </section>
          </div>
        </template>
      </UModal>

      <!-- ================= MODALES: TOTP ================= -->
      <UModal
        :open="totpDialog === 'setup'"
        title="Activar la app autenticadora"
        :dismissible="!totpBusy"
        @update:open="(open: boolean) => { if (!open) totpDialog = null }"
      >
        <template #body>
          <div class="flex flex-col gap-4">
            <template v-if="!totpSetup">
              <p class="text-muted text-sm">
                Confirma tu contraseña para generar la clave de tu app.
              </p>
              <UFormField label="Contraseña actual">
                <UInput
                  v-model="totpPassword"
                  type="password"
                  autocomplete="current-password"
                  class="w-full"
                  @keydown.enter="totpPassword && startTotpSetup()"
                />
              </UFormField>
            </template>
            <template v-else>
              <p class="text-muted text-sm">
                En tu app autenticadora elige «Añadir cuenta» y escanea este código QR.
              </p>
              <div class="flex justify-center">
                <Qrcode
                  :value="totpSetup.otpauthUri"
                  class="size-44 rounded-md bg-white p-2"
                />
              </div>
              <p class="text-muted text-sm">
                ¿No puedes escanear? Elige «Introducir clave» (tipo «Basada en tiempo») y escribe:
              </p>
              <code class="bg-elevated block break-all rounded-md p-3 text-center font-mono text-base tracking-wider select-all">
                {{ totpSetup.secret }}
              </code>
              <UButton
                :to="totpSetup.otpauthUri"
                external
                label="Abrir en la app de este dispositivo (móvil)"
                icon="i-lucide-external-link"
                color="neutral"
                variant="link"
                class="self-start"
              />
              <UFormField label="Código de 6 dígitos que muestra la app">
                <UInput
                  v-model="totpCode"
                  inputmode="numeric"
                  autocomplete="one-time-code"
                  maxlength="6"
                  class="w-full"
                  @keydown.enter="totpCode && confirmTotp()"
                />
              </UFormField>
            </template>
            <UAlert
              v-if="totpFormError"
              color="error"
              variant="subtle"
              icon="i-lucide-circle-x"
              :title="totpFormError"
              role="alert"
            />
          </div>
        </template>
        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="totpBusy"
              @click="totpDialog = null"
            />
            <UButton
              v-if="!totpSetup"
              label="Continuar"
              :loading="totpBusy"
              :disabled="!totpPassword"
              @click="startTotpSetup"
            />
            <UButton
              v-else
              label="Activar"
              :loading="totpBusy"
              :disabled="totpCode.trim().length !== 6"
              @click="confirmTotp"
            />
          </div>
        </template>
      </UModal>

      <UModal
        :open="totpDialog === 'disable' || totpDialog === 'regenerate'"
        :title="totpDialog === 'disable' ? 'Desactivar la app autenticadora' : 'Códigos de recuperación nuevos'"
        :dismissible="!totpBusy"
        @update:open="(open: boolean) => { if (!open) totpDialog = null }"
      >
        <template #body>
          <div class="flex flex-col gap-4">
            <p class="text-muted text-sm">
              {{ totpDialog === 'disable'
                ? 'El login volverá a pedir solo la contraseña (o el código por correo, si lo tienes activo).'
                : 'Los códigos anteriores dejarán de valer.' }}
            </p>
            <UFormField label="Contraseña actual">
              <UInput
                v-model="totpPassword"
                type="password"
                autocomplete="current-password"
                class="w-full"
                @keydown.enter="totpPassword && (totpDialog === 'disable' ? disableTotp() : regenerateCodes())"
              />
            </UFormField>
            <UAlert
              v-if="totpFormError"
              color="error"
              variant="subtle"
              icon="i-lucide-circle-x"
              :title="totpFormError"
              role="alert"
            />
          </div>
        </template>
        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="totpBusy"
              @click="totpDialog = null"
            />
            <UButton
              v-if="totpDialog === 'disable'"
              label="Desactivar"
              color="error"
              :loading="totpBusy"
              :disabled="!totpPassword"
              @click="disableTotp"
            />
            <UButton
              v-else
              label="Generar códigos"
              :loading="totpBusy"
              :disabled="!totpPassword"
              @click="regenerateCodes"
            />
          </div>
        </template>
      </UModal>

      <UModal
        :open="totpDialog === 'codes'"
        title="Guarda tus códigos de recuperación"
        :dismissible="false"
        :close="false"
      >
        <template #body>
          <div class="flex flex-col gap-4">
            <UAlert
              color="warning"
              variant="subtle"
              icon="i-lucide-triangle-alert"
              title="Solo se muestran ahora"
              description="Cada código vale una vez. Si pierdes el móvil, es la única forma de entrar sin tocar la API."
            />
            <ul class="grid grid-cols-2 gap-2 font-mono text-sm">
              <li
                v-for="c in recoveryCodes"
                :key="c"
                class="bg-elevated rounded-md px-3 py-1.5 text-center select-all"
              >
                {{ c }}
              </li>
            </ul>
            <div class="flex flex-wrap gap-2">
              <UButton
                label="Copiar"
                icon="i-lucide-copy"
                color="neutral"
                variant="soft"
                @click="copyCodes"
              />
              <UButton
                label="Descargar .txt"
                icon="i-lucide-download"
                color="neutral"
                variant="soft"
                @click="downloadCodes"
              />
            </div>
          </div>
        </template>
        <template #footer>
          <div class="flex w-full justify-end">
            <UButton
              label="Ya los he guardado"
              @click="totpDialog = null; recoveryCodes = []"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: revocar una sesión ================= -->
      <UModal
        v-model:open="revokeOpen"
        title="¿Cerrar esta sesión?"
        :dismissible="sessionAction === null"
        :close="sessionAction === null"
      >
        <template #body>
          <p
            v-if="revokeTarget"
            class="text-muted text-sm"
          >
            Se cerrará la sesión de
            <span class="font-medium text-highlighted">{{ deviceLabel(revokeTarget.userAgent) }}</span>.
            Si es otro dispositivo, tendrá que volver a iniciar sesión. Esta acción no se puede deshacer.
          </p>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="sessionAction !== null"
              @click="revokeOpen = false"
            />
            <UButton
              label="Cerrar sesión"
              icon="i-lucide-log-out"
              color="error"
              :loading="sessionAction === 'revoke'"
              @click="confirmRevoke"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: revocar las demás ================= -->
      <UModal
        v-model:open="othersOpen"
        title="¿Cerrar las demás sesiones?"
        :dismissible="sessionAction === null"
        :close="sessionAction === null"
      >
        <template #body>
          <p class="text-muted text-sm">
            Se cerrarán todas las sesiones menos esta. Los demás dispositivos tendrán que volver a iniciar sesión.
            Esta acción no se puede deshacer.
          </p>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="sessionAction !== null"
              @click="othersOpen = false"
            />
            <UButton
              label="Cerrar las demás"
              icon="i-lucide-log-out"
              color="error"
              :loading="sessionAction === 'others'"
              @click="confirmRevokeOthers"
            />
          </div>
        </template>
      </UModal>

      <!-- ================= MODAL: cerrar todas ================= -->
      <UModal
        v-model:open="logoutAllOpen"
        title="¿Cerrar todas las sesiones?"
        :dismissible="sessionAction === null"
        :close="sessionAction === null"
      >
        <template #body>
          <p class="text-muted text-sm">
            Se cerrarán <span class="font-medium text-highlighted">todas</span> las sesiones, incluida esta. Saldrás
            de la cuenta y tendrás que volver a iniciar sesión. Esta acción no se puede deshacer.
          </p>
        </template>

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <UButton
              label="Cancelar"
              color="neutral"
              variant="soft"
              :disabled="sessionAction !== null"
              @click="logoutAllOpen = false"
            />
            <UButton
              label="Cerrar todas y salir"
              icon="i-lucide-shield-off"
              color="error"
              :loading="sessionAction === 'all'"
              @click="confirmLogoutAll"
            />
          </div>
        </template>
      </UModal>
    </template>
  </UDashboardPanel>
</template>
