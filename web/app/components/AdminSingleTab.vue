<script setup lang="ts">
// Una sola pestaña del panel a la vez, como WhatsApp Web. La pestaña activa
// retiene un Web Lock; "Usar aquí" se lo roba y a la otra le llega un AbortError.
// El aviso solo tapa la página, no la desmonta: un formulario a medias sobrevive.
// shortcut: sin contexto seguro (http fuera de localhost) no hay navigator.locks y no se bloquea.
const blocked = ref(false)
const dialog = useTemplateRef('dialog')
let release: (() => void) | undefined
let alive = true

function acquire(steal = false) {
  navigator.locks?.request('admin-single-tab', steal ? { steal } : { ifAvailable: true }, (lock) => {
    blocked.value = !lock
    if (!lock || !alive) return
    return new Promise<void>((resolve) => {
      release = resolve
    })
  }).catch((e: unknown) => {
    if (e instanceof DOMException && e.name === 'AbortError') blocked.value = true
    else throw e
  })
}

function sync() {
  if (blocked.value && !dialog.value?.open) dialog.value?.showModal()
  else if (!blocked.value) dialog.value?.close()
}

watch(blocked, sync)
onMounted(() => acquire())
onBeforeUnmount(() => {
  alive = false
  release?.()
})
</script>

<template>
  <!-- @close="sync": Chrome deja cerrar el dialog con un segundo Esc pese al cancel.prevent. -->
  <dialog
    ref="dialog"
    aria-labelledby="admin-single-tab-title"
    class="m-auto max-w-sm rounded-lg border border-default bg-default p-6 text-center text-default backdrop:bg-black/60"
    closedby="none"
    @cancel.prevent
    @keydown.esc.prevent
    @close="sync"
  >
    <h2
      id="admin-single-tab-title"
      class="font-semibold"
    >
      El panel está abierto en otra pestaña
    </h2>
    <p class="mt-2 mb-5 text-sm text-muted">
      Solo se puede usar en una pestaña a la vez. Si continúas aquí, la otra quedará en pausa.
    </p>
    <UButton
      label="Usar aquí"
      @click="acquire(true)"
    />
  </dialog>
</template>
