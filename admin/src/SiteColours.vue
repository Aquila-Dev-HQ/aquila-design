<script setup lang="ts">
// The colours a site adds to the built-in ones, one row each. It changes nothing itself.
//
// UFormField, UInput and UButton are the admin app's components, found by name at runtime.
import ValueField from './ValueField.vue'

defineProps<{
  colours: { id: number; name: string; value: string }[]
  /** By `colors[<index>].name` and `colors[<index>].value`. */
  errors: Record<string, string>
}>()
const emit = defineEmits<{
  change: [index: number, change: { name?: string; value?: string }]
  remove: [index: number]
  add: []
}>()
</script>

<template>
  <div class="colours">
    <div v-for="(colour, index) in colours" :key="colour.id" class="colour" data-test="colour" role="group" :aria-label="`Colour ${colour.name || index + 1}`">
      <UFormField label="Name" :error="errors[`colors[${index}].name`]">
        <UInput :model-value="colour.name" spellcheck="false" @update:model-value="emit('change', index, { name: String($event ?? '') })" />
      </UFormField>
      <ValueField
        :definition="{ name: `colors[${index}].value`, label: 'Value', kind: 'colour' }"
        :picks="`the colour ${colour.name || index + 1}`"
        :model-value="colour.value"
        :error="errors[`colors[${index}].value`]"
        @update:model-value="emit('change', index, { value: $event })"
      />
      <UButton
        label="Remove"
        :aria-label="`Remove the colour ${colour.name || index + 1}`"
        color="neutral"
        variant="ghost"
        class="remove"
        @click="emit('remove', index)"
      />
    </div>
    <UButton label="Add a colour" icon="i-lucide-plus" color="neutral" variant="outline" class="add" @click="emit('add')" />
  </div>
</template>

<style scoped>
.colours {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.colour {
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
