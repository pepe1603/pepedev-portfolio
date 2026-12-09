<script setup lang="ts">
// ======================================================================
// PÁGINA 403 (SIN PERMISOS)
//
// Distinta del 401: aquí el usuario SÍ tiene sesión, pero su rol no es ADMIN.
// El middleware de /admin/** redirige aquí. Se ofrece salir o volver al
// portfolio; no se le manda al login porque ya está autenticado.
//
// Se muestra el email de la sesión para que quede claro CON QUÉ CUENTA se ha
// entrado: es lo que explica el 403 cuando alguien arrastra una sesión
// antigua (o entró con la cuenta equivocada) y cree que sí es administrador.
//
// Detalles de pulido: responde con estado HTTP 403 real (no un 200 con texto,
// que un monitor o un crawler leerían como página válida), y sin sesión no se
// pinta: /403 no tiene sentido para quien no ha entrado, así que va al login.
// La acción principal es entrar con OTRA cuenta (cierra sesión y abre el login).
// ======================================================================
definePageMeta({
  layout: 'auth',
  middleware: async () => {
    // useLocalePath necesita el contexto de Nuxt: se pide antes del await.
    const localePath = useLocalePath()
    const session = useUserSession()
    if (!session.ready.value) {
      await session.fetch()
    }
    if (!session.loggedIn.value) {
      return navigateTo(localePath('/login'))
    }
  }
})
const { t } = useI18n()
const localePath = useLocalePath()
setResponseStatus(403)
useSeoMeta({ title: () => t('forbidden.seoTitle'), robots: 'noindex' })

const { user } = useUserSession()
const { logout } = useLogout()

// Cerrar sesión llama al BFF, así que el botón se marca mientras tanto para
// que no se dispare dos veces con dobles pulsaciones.
const signingOut = ref(false)

async function handleLogout() {
  signingOut.value = true
  try {
    await logout(localePath('/login'))
  } finally {
    signingOut.value = false
  }
}
</script>

<template>
  <UPageCard class="w-full max-w-md text-center">
    <div class="space-y-3">
      <div class="bg-error/10 mx-auto flex size-16 items-center justify-center rounded-full">
        <UIcon
          name="i-lucide-shield-off"
          class="text-error size-8"
          aria-hidden="true"
        />
      </div>
      <p class="text-error text-sm font-semibold tracking-widest">
        403
      </p>
    </div>

    <h1 class="text-highlighted text-xl font-semibold">
      {{ t('forbidden.title') }}
    </h1>

    <p class="text-muted text-sm">
      {{ t('forbidden.text') }}
    </p>

    <p
      v-if="user?.email"
      class="text-muted text-xs"
    >
      {{ t('forbidden.signedInAs') }}
      <span class="text-default font-medium">{{ user.email }}</span>.
      {{ t('forbidden.hint') }}
    </p>

    <template #footer>
      <div class="flex flex-col gap-2 sm:flex-row sm:justify-center">
        <UButton
          :label="t('forbidden.switchAccount')"
          icon="i-lucide-log-out"
          :loading="signingOut"
          @click="handleLogout"
        />
        <UButton
          :to="localePath('/')"
          :label="t('forbidden.toPortfolio')"
          icon="i-lucide-house"
          color="neutral"
          variant="subtle"
        />
      </div>
    </template>
  </UPageCard>
</template>
