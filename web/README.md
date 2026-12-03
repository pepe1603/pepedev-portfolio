# web — frontend del portafolio

Nuxt 4 + Nuxt UI + Tailwind CSS v4 (SSR, i18n ES/EN). Consume la API de `../api`.

## Desarrollo

```bash
cp .env.example .env     # URL de la API y del sitio
pnpm install
pnpm dev                 # http://localhost:3000
```

| Script | Qué hace |
|---|---|
| `pnpm dev` | servidor de desarrollo |
| `pnpm build` | build de producción |
| `pnpm preview` | sirve el build |
| `pnpm lint` | ESLint |
| `pnpm typecheck` | `nuxt typecheck` |

`postinstall` ejecuta `nuxt prepare`.

## Más

- Flujo de ramas y releases: [CONTRIBUTING.md](./CONTRIBUTING.md).
- Con Docker, producción y resto de documentación: [README raíz](../README.md).
