// Agrupación de tecnologías para los filtros de /proyectos: "Vue", "Vue 3" y "Vue / Nuxt"
// cuentan como Vue; "Vue / Nuxt" cuenta además como Nuxt. Es texto libre de la API, así que
// se normaliza aquí y no en los datos.
import { TECH_ICON_FALLBACK, techIcon } from './techIcons'

export interface TechGroup {
  key: string
  label: string
  /** Icono propio de la marca, o null si no lo hay (se muestra el nombre corto). */
  icon: string | null
  short: string
  count: number
}

// Sinónimos que no se resuelven solos quitando versión y separadores.
const ALIAS: Record<string, string> = { 'vue.js': 'vue', 'nuxt.js': 'nuxt', 'postgres': 'postgresql' }

// Tecnologías de backend primero, en este orden; el resto va por nº de proyectos.
const PRIORITY = ['java', 'spring boot', 'spring', 'postgresql', 'redis', 'docker']

/** Grupos (clave y etiqueta) a los que pertenece una tecnología escrita a mano. */
export function techParts(tech: string): { key: string, label: string }[] {
  return tech
    .split(/\s*(?:\/|\||,|;|&|\by\b|\band\b)\s*/)
    .map(p => p.replace(/\d+(?:\.\d+)*/g, '').replace(/\s+/g, ' ').trim())
    .filter(Boolean)
    .map((label) => {
      const key = ALIAS[label.toLowerCase()] ?? label.toLowerCase()
      return { key, label: key === 'vue' ? 'Vue' : key === 'nuxt' ? 'Nuxt' : label }
    })
}

/** Nombre corto para tecnologías sin icono: nombres breves tal cual, compuestos en iniciales. */
export function shortName(label: string): string {
  const words = label.split(/\s+/)
  if (words.length > 1) return words.map(w => w[0]).join('').slice(0, 3).toUpperCase()
  return label.length <= 5 ? label : label.slice(0, 4)
}

/** Grupos únicos de todos los proyectos, ordenados: backend prioritario, luego por uso. */
export function buildTechGroups(stacks: string[][]): TechGroup[] {
  const map = new Map<string, TechGroup>()
  for (const stack of stacks) {
    const seen = new Set<string>()
    for (const tech of stack) {
      for (const { key, label } of techParts(tech)) {
        if (seen.has(key)) continue
        seen.add(key)
        const group = map.get(key)
        if (group) {
          group.count++
          continue
        }
        const icon = techIcon(label)
        map.set(key, { key, label, icon: icon === TECH_ICON_FALLBACK ? null : icon, short: shortName(label), count: 1 })
      }
    }
  }
  const rank = (k: string) => PRIORITY.includes(k) ? PRIORITY.indexOf(k) : PRIORITY.length
  return [...map.values()].sort((a, b) => rank(a.key) - rank(b.key) || b.count - a.count || a.label.localeCompare(b.label))
}

export function projectHasTech(stack: string[], key: string): boolean {
  return stack.some(tech => techParts(tech).some(p => p.key === key))
}
