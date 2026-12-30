<script setup lang="ts">
// The files of the fonts folder, by family, each with its weight and style. It changes nothing itself.
//
// UFormField and USelect are the admin app's components, found by name at runtime.
import { computed } from 'vue'
import type { Font, Placement } from './api'

const props = defineProps<{
  /** The built-in fonts are passed over; only the families of the fonts folder are listed. */
  fonts: Font[]
  /** The weight and style of each file, empty where there is none. */
  faces: Record<string, Placement>
  /** By `faces[<file>]`. */
  errors: Record<string, string>
  /** What is wrong with the folders that are not families, and font files outside a folder. */
  problems: string[]
}>()
// `change` names the file and the part of its placement that was chosen: the weight or the style.
const emit = defineEmits<{ change: [file: string, change: Partial<Placement>] }>()

// The weights on offer: 100 to 900, and the whole range for a variable font.
const WEIGHTS = [
  ...[1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => ({ label: `${n}00`, value: `${n}00` })),
  { label: 'variable', value: '100 900' },
]
const STYLES = ['normal', 'italic'].map((style) => ({ label: style, value: style }))

// The families of the folder, each with all of its files: the unplaced ones first.
const families = computed(() =>
  props.fonts
    .filter((font) => !font.builtIn)
    .map((font) => ({ ...font, files: [...font.unplaced, ...font.faces.map((face) => face.file)] })),
)
// Whether an unplaced file still lacks a weight or a style in the form, so that it gets the hint to choose them.
const incomplete = (font: Font, file: string) =>
  font.unplaced.includes(file) && !(props.faces[file]?.weight && props.faces[file]?.style)
</script>

<template>
  <div class="fonts">
    <ul v-if="problems.length" class="problems">
      <li v-for="problem in problems" :key="problem">{{ problem }}</li>
    </ul>
    <fieldset v-for="family in families" :key="family.key" class="family">
      <legend>{{ family.label }}</legend>
      <ul v-if="family.problems.length" class="problems">
        <li v-for="problem in family.problems" :key="problem">{{ problem }}</li>
      </ul>
      <div v-for="file in family.files" :key="file" class="file" :data-file="file" role="group" :aria-label="file">
        <p class="name">{{ file }}</p>
        <p v-if="incomplete(family, file)" class="hint">
          {{
            family.clashed.includes(file)
              ? 'Another file has this weight and style. Choose another, or remove one of the files.'
              : 'Choose a weight and style for this file'
          }}
        </p>
        <div class="choices">
          <UFormField label="Weight" :error="errors[`faces[${file}]`]">
            <USelect
              :model-value="faces[file]?.weight || undefined"
              :items="WEIGHTS"
              class="wide"
              @update:model-value="emit('change', file, { weight: String($event) })"
            />
          </UFormField>
          <UFormField label="Style">
            <USelect
              :model-value="faces[file]?.style || undefined"
              :items="STYLES"
              class="wide"
              @update:model-value="emit('change', file, { style: String($event) })"
            />
          </UFormField>
        </div>
      </div>
    </fieldset>
  </div>
</template>

<style scoped>
.fonts {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.family {
  min-width: 0;
}
legend {
  font-weight: 600;
}
.file {
  margin-top: 0.5rem;
}
.name {
  overflow-wrap: anywhere;
  font-size: 0.875rem;
}
.hint,
.problems {
  color: var(--ui-text-muted, #5c636b);
  font-size: 0.875rem;
}
.problems {
  list-style: disc;
  padding-left: 1.25rem;
}
.choices {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0.5rem;
}
.wide {
  width: 100%;
}
</style>
