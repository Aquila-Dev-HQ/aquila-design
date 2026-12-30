<script setup lang="ts">
// The colours a site adds to the built-in ones, one row each. It changes nothing itself.
//
// UFormField, UInput and UButton are the admin app's components, found by name at runtime.
import ValueField from './ValueField.vue'

defineProps<{
  /** The rows in order; the id is each row's key, so that a row keeps its controls when one above it is removed. */
  colors: { id: number; name: string; value: string }[]
  /** By `colors[<index>].name` and `colors[<index>].value`. */
  errors: Record<string, string>
}>()
// Rows are named by their position. `change` carries the part of the row that was typed: the name or the value.
const emit = defineEmits<{
  change: [index: number, change: { name?: string; value?: string }]
  remove: [index: number]
  add: []
}>()
</script>

<template>
  <div class="colors">
    <div v-for="(color, index) in colors" :key="color.id" class="color" data-test="color" role="group" :aria-label="`Color ${color.name || index + 1}`">
      <UFormField label="Name" :error="errors[`colors[${index}].name`]">
        <UInput :model-value="color.name" spellcheck="false" @update:model-value="emit('change', index, { name: String($event ?? '') })" />
      </UFormField>
      <ValueField
        :definition="{ name: `colors[${index}].value`, label: 'Value', kind: 'color' }"
        :picks="`the color ${color.name || index + 1}`"
        :model-value="color.value"
        :error="errors[`colors[${index}].value`]"
        @update:model-value="emit('change', index, { value: $event })"
      />
      <UButton
        label="Remove"
        :aria-label="`Remove the color ${color.name || index + 1}`"
        color="neutral"
        variant="ghost"
        class="remove"
        @click="emit('remove', index)"
      />
    </div>
    <UButton label="Add a color" icon="i-lucide-plus" color="neutral" variant="outline" class="add" @click="emit('add')" />
  </div>
</template>

<style scoped>
.colors {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.color {
  display: grid;
  grid-template-columns: minmax(7rem, 1fr) minmax(12rem, 2fr) auto;
  gap: 0.5rem;
  align-items: start;
}
.remove {
  margin-top: 1.5rem;
}
.add {
  align-self: flex-start;
}
</style>
