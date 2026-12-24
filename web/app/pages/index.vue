<script setup lang="ts">
// ======================================================================
// LANDING (raíz)
//
// Concentra la presentación del portfolio: hero, perfil, skills,
// experiencia y contacto. A propósito no hay una ruta por sección: el
// portfolio público son cuatro rutas (/, /proyectos, /proyectos/[slug],
// /certificados) y lo demás vive aquí dentro.
//
// Los datos salen de GET /public/profile con el idioma activo. La key de
// useAsyncData no cambia al cambiar de idioma, así que lang va en `watch`:
// sin eso, pulsar EN en la cabecera no re-lanzaría la petición y el
// contenido seguiría en el idioma anterior.
//
// Si la API no responde no se monta NINGUNA sección: una landing con el
// nombre vacío y huecos por todos lados es peor que un aviso claro.
// ======================================================================
const api = useApi()
const lang = useLang()
const config = useRuntimeConfig()
const { t } = useI18n()

const { data: profile, error } = await useAsyncData(
  'landing-profile',
  () => api.getPublic<ProfilePublicDTO>('/public/profile'),
  { watch: [lang] }
)

useSeoMeta({
  title: () => profile.value
    ? `${profile.value.fullName} — ${profile.value.headline}`
    : t('seo.title'),
  description: () => profile.value?.headline ?? t('seo.description'),
  ogTitle: () => profile.value
    ? `${profile.value.fullName} — ${profile.value.headline}`
    : t('seo.title'),
  ogDescription: () => profile.value?.headline ?? t('seo.description'),
  // El avatar real del perfil como imagen social; si no hay, la página
  // queda con el og:url global sin imagen, que es preferible a una
  // imagen inventada.
  ogImage: () => profile.value?.avatarUrl ?? undefined
})

// ======================================================================
// JSON-LD Person
//
// schema.org/Person con los datos del perfil para que los buscadores
// asocien el sitio a una persona. Dos detalles:
//
//   1. `</` en cualquier posición cierra un <script> desde dentro; el
//      reemplazo por `<\/` es el truco estándar para que un bio con
//      esos caracteres no rompa el bloque.
//   2. Los campos opcionales van como undefined y JSON.stringify los
//      omite: un sameAs vacío o un image null es peor que no existir.
// ======================================================================
const personJsonLd = computed(() => {
  const p = profile.value
  if (!p) return ''

  const sameAs = [p.githubUrl, p.linkedinUrl, p.websiteUrl]
    .filter((url): url is string => Boolean(url))

  return JSON.stringify({
    '@context': 'https://schema.org',
    '@type': 'Person',
    'name': p.fullName,
    'jobTitle': p.headline,
    'description': p.bio,
    'url': config.public.siteUrl,
    'image': p.avatarUrl ?? undefined,
    'email': p.emailPublic ?? undefined,
    'sameAs': sameAs.length ? sameAs : undefined
  }).replaceAll('</', '<\\/')
})

useHead({
  script: [
    {
      type: 'application/ld+json',
      innerHTML: () => personJsonLd.value
    }
  ]
})

const cvLink = useCvLink(profile)

const { data: certificates, pending: certificatesPending, error: certificatesError } = await useAsyncData(
  'home-certificates',
  () => api.getPublic<CertificatePublicDTO[]>('/public/certificates'),
  { watch: [lang] }
)

// Proyectos con su propia petición: si falla, la home sigue mostrando el resto.
const { data: projects, pending: projectsPending, error: projectsError } = await useAsyncData(
  'home-projects',
  () => api.getPublic<ProjectSummaryDTO[]>('/public/projects'),
  { watch: [lang] }
)

const contactLinks = computed(() => {
  const p = profile.value
  if (!p) return []

  return [
    p.githubUrl
      ? {
          label: 'GitHub',
          to: p.githubUrl,
          icon: 'i-simple-icons-github'
        }
      : null,
    p.linkedinUrl
      ? {
          label: 'LinkedIn',
          to: p.linkedinUrl,
          icon: 'i-simple-icons-linkedin'
        }
      : null
  ].filter(link => link !== null)
})
</script>

<template>
  <UPage>
    <UAlert
      v-if="error"
      color="error"
      variant="subtle"
      icon="i-lucide-cloud-off"
      :title="t('profile.loadError')"
      :description="t('common.apiDown')"
      class="mb-8 mt-20"
    />

    <template v-else-if="profile">
      <RevealOnScroll
        animation="blur"
        class="flex items-center justify-center min-h-screen"
      >
        <HeroSection
          :profile="profile"
          :cv-url="cvLink ?? undefined"
        />
      </RevealOnScroll>

      <div class="flex flex-col gap-20 sm:gap-24 lg:gap-28">
        <RevealOnScroll animation="blur">
          <ProfileSection :profile="profile" />
        </RevealOnScroll>

        <RevealOnScroll animation="blur">
          <ProjectsSection
            :projects="projects"
            :pending="projectsPending"
            :error="!!projectsError"
          />
        </RevealOnScroll>

        <RevealOnScroll animation="blur">
          <SkillsSection :skills="profile.skills" />
        </RevealOnScroll>

        <RevealOnScroll animation="blur">
          <CertificatesSection
            :certificates="certificates"
            :pending="certificatesPending"
            :error="!!certificatesError"
          />
        </RevealOnScroll>

        <RevealOnScroll animation="blur">
          <ExperienceSection :experiences="profile.experiences" />
        </RevealOnScroll>

        <RevealOnScroll animation="blur">
          <ContactSection
            :links="contactLinks"
            :email="profile.emailPublic ?? undefined"
            :location="profile.location ?? undefined"
            :cv-url="cvLink ?? undefined"
          />
        </RevealOnScroll>
      </div>
    </template>
  </UPage>
</template>
