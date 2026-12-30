<script setup lang="ts">
// One value, with the control its kind takes.
//
// UFormField, UInput, USelect and UButton are the admin app's components, found by name at runtime.
import { computed } from 'vue'
import type { Definition } from './api'

const props = defineProps<{
  /** The kind decides the control: a menu for a font, otherwise an input, with a picker for a color. */
  definition: Pick<Definition, 'name' | 'label' | 'kind'>
  modelValue: string
  /** The message of a refused save about this value. */
  error?: string
  /** What the colour picker says it picks, where the label alone does not tell; the label when it is left out. */
  picks?: string
  /** What an empty optional value comes out as. */
  placeholder?: string
  /** The fonts to choose from, for a value of the kind font. */
  fonts?: { label: string; value: string }[]
}>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

// Shadows that can be filled in with one click; the input still takes any other.
const SHADOWS = [
  { label: 'None', value: 'none' },
  { label: 'Soft', value: '0 1px 3px rgb(0 0 0 / 0.12)' },
  { label: 'Strong', value: '0 4px 12px rgb(0 0 0 / 0.2)' },
]

/** The colour picker takes six hex digits only; other forms of a colour leave it at black. */
const picked = computed(() => {
  const hex = /^#([\da-f]{3,4}|[\da-f]{6}|[\da-f]{8})$/i.exec(props.modelValue)?.[1].toLowerCase()
  if (!hex) return '#000000'
  return '#' + (hex.length < 6 ? [...hex.slice(0, 3)].map((digit) => digit + digit).join('') : hex.slice(0, 6))
})

// The value, when it is one of the fonts on offer. A font that is not on offer selects nothing, and the menu shows its
// name as the placeholder.
const chosen = computed(() => (props.fonts?.some((font) => font.value === props.modelValue) ? props.modelValue : undefined))
// Emits the new value as a text; a cleared control gives the empty text.
const update = (value: unknown) => emit('update:modelValue', String(value ?? ''))
// The hint at an optional value that is left empty: the placeholder then shows what it comes out as.
const derived = computed(() => (props.placeholder !== undefined && !props.modelValue ? 'derived' : undefined))
</script>

<template>
  <UFormField :label="definition.label" :error="error" :hint="derived">
    <USelect
      v-if="definition.kind === 'font'"
      :model-value="chosen"
      :items="fonts"
      :placeholder="modelValue || 'Choose a font'"
      class="wide"
      @update:model-value="update"
    />
    <div v-else class="row">
      <span v-if="definition.kind === 'color'" class="swatch" data-test="swatch" aria-hidden="true" :style="{ backgroundColor: modelValue }" />
      <UInput :model-value="modelValue" :placeholder="placeholder" class="wide" spellcheck="false" @update:model-value="update" />
      <input
        v-if="definition.kind === 'color'"
        type="color"
        class="picker"
        :aria-label="`Pick ${picks ?? definition.label}`"
        :value="picked"
        @input="update(($event.target as HTMLInputElement).value)"
      />
    </div>
    <div v-if="definition.kind === 'shadow'" class="row shadows">
      <UButton
        v-for="shadow in SHADOWS"
        :key="shadow.label"
        :label="shadow.label"
        color="neutral"
        variant="outline"
        size="sm"
        @click="update(shadow.value)"
      />
    </div>
  </UFormField>
</template>

<style scoped>
.row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.shadows {
  margin-top: 0.5rem;
}
.wide {
  flex: 1;
  width: 100%;
}
.swatch {
  flex: none;
  width: 1.75rem;
  height: 1.75rem;
  border: 1px solid var(--ui-border, #d5d9de);
  border-radius: 0.375rem;
}
.picker {
  flex: none;
  width: 2.25rem;
  height: 2rem;
  cursor: pointer;
}
</style>
