# Requisitos del producto — pepedev-portfolio

> Estado: borrador v2 · Última actualización: 2026-08-24

## 1. Contexto y objetivo

Crear un portafolio web personal, público y de alto rendimiento que presente mi perfil,
proyectos y certificaciones a **reclutadores y empresas**, con un panel CRM privado para
gestionar todo el contenido. El sitio debe demostrar, por sí mismo, buenas prácticas de
ingeniería (SEO, rendimiento, seguridad, i18n).

- Perfil GitHub: <https://github.com/pepe1603>
- Producción final: VPS Hostinger (migrar cuando todo funcione localmente).

Objetivos medibles:

- Que un reclutador entienda quién soy, qué hago y cómo contactarme en menos de 30 segundos.
- Lighthouse >= 90 en Performance, SEO, Accessibility y Best Practices.
- Contenido gestionable sin tocar código (CRM propio).

## 2. Audiencia

| Perfil | Qué busca | Implicación de diseño |
|---|---|---|
| Reclutadores / RRHH | Perfil rápido, stack, certificados, CV, contacto | Hero claro, CV descargable, CTA visible |
| Tech leads / empresas | Calidad técnica, proyectos reales, código | Detalle de proyectos, links a repos, perfil GitHub |
| Otros devs / comunidad | Mi trabajo y aprendizaje | Secciones claras y navegación simple |

## 3. Alcance

### Dentro del alcance (v1)

- Vista landing page (home completa).
- Proyectos con slug y página de detalle.
- Sección de certificados y cursos.
- Contacto + descarga de CV (ES/EN).
- CRM privado con auth JWT y acceso mediante teclas combinadas.
- Multiidioma español e inglés.
- Enlace/integración con el perfil de GitHub.

### Fuera del alcance (v1)

- **Blog** (descartado explícitamente por decisión propia).
- Comentarios, newsletter, app móvil, multiusuario con roles avanzados.

## 4. Requisitos funcionales

Prioridad MoSCoW: `M` = Must, `S` = Should, `C` = Could.

### RF-01 · Landing page (`M`)

- Hero con nombre, rol/título y CTA ("Ver proyectos", "Descargar CV", "Contacto").
- Sección "Sobre mí" breve con foto/avatar.
- Skills agrupadas por categoría (lenguajes, frameworks, herramientas).
- Experiencia/línea de tiempo.
- Destacados: máx. 3 proyectos y/o certificados recientes.
- Enlaces sociales visibles (GitHub, LinkedIn, email).

### RF-02 · Proyectos (`M`)

- URLs amigables por slug (`/proyectos/{slug}`).
- Listado paginado o scroll infinito con filtros por stack/tecnología.
- Tarjeta: título, resumen, tags de stack, miniatura.
- Detalle: descripción completa, galería de imágenes, rol propio, problemas resueltos
  y decisiones técnicas, link a repo y demo, periodo.
- Estados borrador/publicado; solo lo publicado es visible públicamente.

### RF-03 · Certificados y cursos (`M`)

- Listado filtrable por tipo (certificado / curso) y emisor.
- Tarjeta: título, emisor, fecha, imagen, enlace a credencial verificable
  (p. ej. Platzi, freeCodeCamp, AWS, Cisco).
- Orden configurable desde el CRM.

### RF-04 · Contacto + CV (`M`)

- Formulario: nombre, email, asunto, mensaje.
- Anti-spam: honeypot + rate limiting por IP (Redis) + validación server-side.
- Mensaje almacenado en DB y notificado a mi email vía SMTP configurable.
- CV en PDF descargable (versiones ES y EN) con botón siempre accesible.

### RF-05 · CRM / Panel admin (`M`)

- Acceso discreto: combinación de teclas en el sitio público (p. ej. `Ctrl+Shift+A`)
  abre un modal de login o navega a una ruta oculta no indexada.
- Auth real en backend: email + password, JWT access (~15 min) + refresh rotativo,
  BCrypt, rate limit en login.
  > Nota: el atajo de teclado es discreción, NO seguridad. La seguridad vive en el backend.
- CRUD de proyectos: crear/editar/publicar/despublicar/reordenar destacados.
- CRUD de certificados y cursos.
- Bandeja de mensajes de contacto (marcar leído/archivado/borrar).
- Subida de archivos (imágenes, PDFs, CV): el upload devuelve una URL que se guarda en
  la columna/array correspondiente de la entidad (en `profile`, `projects` o `certificates`).
- Gestión del CV: subir el PDF y activar `cv_url_es` / `cv_url_en` en `profile`.

### RF-06 · Internacionalización (`S`)

- Sitio completo ES/EN con selector persistente.
- Contenido dinámico bilingüe; si falta traducción se sirve la disponible con aviso sutil.

### RF-07 · SEO y compartir (`M`)

- SSR/SSG en Nuxt; meta tags por página (title, description, Open Graph, Twitter Card).
- `sitemap.xml` autogenerado y `robots.txt` (con `/admin` deshabilitado).
- Datos estructurados JSON-LD (Person, CreativeWork).
- Rutas ocultas del CRM excluidas de indexación.

### RF-08 · Integración GitHub (`S`)

- Botones/enlaces al perfil <https://github.com/pepe1603> en landing y proyectos.
- Opcional: mostrar repos fijados vía GitHub API con caché en Redis (evita límites de rate).

### RF-09 · Métricas (`C`)

- Analítica respetuosa con la privacidad (Umami autoalojado o similar), sin cookies invasivas.

## 5. Requisitos no funcionales

| ID | Categoría | Requisito |
|---|---|---|
| RNF-01 | Rendimiento | TTFB < 500 ms en producción; LCP < 2.5 s; imágenes WebP/AVIF con lazy loading |
| RNF-02 | SEO | SSR, HTML semántico, JSON-LD, URLs por slug estables |
| RNF-03 | Accesibilidad | WCAG 2.1 AA: contraste, teclado, alt, focus visible |
| RNF-04 | Responsive | Mobile-first, usable de 320 px a 4K |
| RNF-05 | Seguridad | HTTPS forzado; BCrypt; JWT con expiración y rotación; rate limiting; validación server-side; headers de seguridad; secrets solo por entorno |
| RNF-06 | Privacidad | Consentimiento en formulario; política de privacidad |
| RNF-07 | Disponibilidad | Health checks (API, DB, Redis); restart automático |
| RNF-08 | Mantenibilidad | Código limpio; ESLint/Prettier (web); Spotless/Checkstyle opcional (api); tests en lógica crítica |
| RNF-09 | Portabilidad | Todo configurable por variables de entorno documentadas en `.env.example` |
| RNF-10 | Recursos | JVM ajustada (-Xmx256m–512m); adecuado para VPS ~2 GB junto a Nuxt, PostgreSQL y Redis |

## 6. Modelo de datos

Modelo mínimo: 8 tablas (5 de dominio y 3 de soporte: `audit_log`, `auth_sessions`,
`storage_files`); tablas de contenido solo para entidades con página o filtro propio, el resto
en JSONB bilingüe ES/EN. Definición, columnas, índices y justificación en
[MODELO-DATOS.md](MODELO-DATOS.md).

## 7. Definición de hecho (DoD)

Una feature se considera terminada cuando:

- Funciona en local con `docker compose up` (ver README).
- Pasa lint/typecheck (web) y compilación + tests (api).
- Cubre versión ES y EN si aplica.
- Cumple accesibilidad básica (teclado + labels) y responsive.
- No introduce secretos en código; usa variables de entorno documentadas.
