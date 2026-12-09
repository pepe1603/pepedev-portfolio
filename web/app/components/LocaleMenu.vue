<script setup lang="ts">
// Globo que despliega los idiomas, con check en el activo. Lo usan el footer
// público (escritorio) y el layout de auth.
withDefaults(defineProps<{ side?: 'top' | 'bottom' }>(), { side: 'bottom' })

const { t, locale, locales, setLocale } = useI18n()

const items = computed(() =>
  locales.value.map(l => ({
    label: l.name ?? l.code,
    type: 'checkbox' as const,
    checked: l.code === locale.value,
    onSelect: () => setLocale(l.code)
  }))
)
</script>

<template>
  <UDropdownMenu
    :items="items"
    :content="{ side, align: 'end' }"
  >
    <UButton
      icon="i-lucide-globe"
      color="neutral"
      variant="ghost"
      :aria-label="t('nav.language', { current: locale.toUpperCase() })"
    />
  </UDropdownMenu>
</template>
