// El destino post-login viaja en ?redirect=, que controla quien arma el enlace.
// Solo se acepta una ruta interna ("/admin/..."): nada de "//host", "\host" ni
// URLs absolutas, que mandarían al usuario recién autenticado a otro sitio.
export function safeRedirect(value: unknown, fallback = '/admin'): string {
  return typeof value === 'string' && /^\/(?![/\\])/.test(value) ? value : fallback
}
