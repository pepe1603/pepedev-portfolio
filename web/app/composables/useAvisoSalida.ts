// Avisa antes de perder cambios sin guardar: navegación interna (Cancelar,
// sidebar, atrás) y cierre/recarga de la pestaña.
export function useAvisoSalida(hayCambios: Ref<boolean>) {
  onBeforeRouteLeave(() => {
    if (!hayCambios.value) return true
    return window.confirm('Tienes cambios sin guardar. ¿Salir y descartarlos?')
  })

  function beforeUnload(event: BeforeUnloadEvent) {
    if (hayCambios.value) event.preventDefault()
  }
  onMounted(() => window.addEventListener('beforeunload', beforeUnload))
  onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload))
}
