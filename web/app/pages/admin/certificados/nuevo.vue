<script setup lang="ts">
definePageMeta({ layout: 'dashboard' })
useSeoMeta({ title: 'Nuevo certificado · Admin' })
</script>

<template>
  <UDashboardPanel id="admin-certificados-nuevo">
    <template #header>
      <UDashboardNavbar title="Nuevo certificado">
        <template #leading>
          <UDashboardSidebarCollapse />
        </template>

        <template #right>
          <ColorModeToggle />
          <UButton
            label="Volver"
            aria-label="Volver"
            :ui="{ label: 'hidden sm:inline' }"
            icon="i-lucide-arrow-left"
            color="neutral"
            variant="soft"
            to="/admin/certificados"
          />
        </template>
      </UDashboardNavbar>
    </template>

    <template #body>
      <AdminCertificateForm />
    </template>
  </UDashboardPanel>
</template>
