<script setup lang="ts">
// The Design screen: loads the site's design values, holds what is being edited, and saves it.
//
// UAlert and UButton are the admin app's components, found by name at runtime.
import { computed, onMounted, ref } from 'vue'
import { failureOf, loadDesign, saveDesign, type Change, type Design, type Placement } from './api'
import FontFiles from './FontFiles.vue'
import PreviewPanel from './PreviewPanel.vue'
import { previewProperties } from './preview'
import SiteColors from './SiteColors.vue'
import ValueField from './ValueField.vue'

// What is being edited: the values, the site's own colours, and the weight and style of each font file.
interface Form {
  values: Record<string, string>
  /** The id keeps a row's controls with it when a row above is removed. */
  colors: { id: number; name: string; value: string }[]
  /** By file; empty where a file has no weight or style yet. */
  faces: Record<string, Placement>
}

// How the last save ended, for the message under the buttons. `refused` is a save with messages at the fields, from
// the server (422) or from this screen; `failed` is any other failure.
type Outcome = { kind: 'saved' } | { kind: 'uncompiled'; output: string } | { kind: 'refused' } | { kind: 'failed'; message: string }
  /** The file is not the one this screen has read, so nothing was saved: it can be read, or it cannot any more. */
  | { kind: 'conflict'; message: string } | { kind: 'unreadable' }

// The headings of the groups the server's definitions name. A group that is not here is shown by its name.
const TITLES: Record<string, string> = {
  colors: 'Colors', spacing: 'Spacing', radius: 'Corner radius', typography: 'Typography', layout: 'Layout', shadows: 'Shadows',
}

/** The server's last answer; null until the first load has come back. */
const design = ref<Design | null>(null)
const form = ref<Form>({ values: {}, colors: [], faces: {} })
/** The form as it was loaded or last saved. */
const loaded = ref<Form>({ values: {}, colors: [], faces: {} })
/**
 * The messages of a refused save, by what they are about: a value's name, `colors[<index>].name`,
 * `colors[<index>].value` or `faces[<file>]`.
 */
const errors = ref<Record<string, string>>({})
const outcome = ref<Outcome | null>(null)
/** Why the last load failed; empty when it did not. */
const loadFailure = ref('')
const saving = ref(false)
/** The values are saved but did not compile, so Save stays on offer: the cause is often outside the values. */
const uncompiled = ref(false)
// The last id given to a colour row.
let rows = 0

// A copy that shares nothing with the form it is made from, so that editing one leaves the other as it was.
const copy = (from: Form): Form => ({
  values: { ...from.values },
  colors: from.colors.map((color) => ({ ...color })),
  faces: Object.fromEntries(Object.entries(from.faces).map(([file, face]) => [file, { ...face }])),
})

// The form for what the server answered: every file of the fonts folder gets an entry, the unplaced ones an empty one.
function formOf(answer: Design): Form {
  const faces: Record<string, Placement> = {}
  for (const font of answer.fonts) {
    for (const file of font.unplaced) faces[file] = { weight: '', style: '' }
    for (const { file, weight, style } of font.faces) faces[file] = { weight, style }
  }
  return {
    values: { ...answer.values },
    colors: (answer.colors ?? []).map(({ name, value }) => ({ id: ++rows, name, value })),
    faces,
  }
}

// Shows the answer, in place of whatever was being edited.
function take(answer: Design) {
  design.value = answer
  loaded.value = formOf(answer)
  form.value = copy(loaded.value)
}

// Reads the design from the server. A failure is kept as a message, and what the screen showed before stays.
async function load() {
  loadFailure.value = ''
  try {
    take(await loadDesign())
  } catch (e) {
    loadFailure.value = failureOf(e).message
  }
}
onMounted(load)

// A form as a text, without the row ids, which are new at every load.
const comparable = ({ values, colors, faces }: Form) =>
  JSON.stringify([values, colors.map(({ name, value }) => [name, value]), faces])
const dirty = computed(() => comparable(form.value) !== comparable(loaded.value))

// What a save sends. A file without a weight and style is left out, which leaves it unplaced.
function change(): Change {
  return {
    fingerprint: design.value?.fingerprint ?? '',
    values: form.value.values,
    colors: form.value.colors.map(({ name, value }) => ({ name, value })),
    faces: Object.fromEntries(Object.entries(form.value.faces).filter(([, face]) => face.weight && face.style)),
  }
}

const HALF_PLACED = 'Choose both a weight and a style, or neither.'
// Whether a file has a weight or a style, but not both.
const halfPlaced = ({ weight, style }: Placement) => !weight !== !style

// A message is about what was sent, so it goes when its field is changed.
function setValue(name: string, value: string) {
  if (form.value.values[name] !== value) delete errors.value[name]
  form.value.values[name] = value
}
function changeColor(index: number, changed: { name?: string; value?: string }) {
  for (const part of Object.keys(changed)) delete errors.value[`colors[${index}].${part}`]
  Object.assign(form.value.colors[index], changed)
}
function place(file: string, changed: Partial<Placement>) {
  const face = Object.assign(form.value.faces[file], changed)
  const key = `faces[${file}]`
  // A half-placed file keeps the message about that until it has both.
  if (errors.value[key] !== HALF_PLACED || !halfPlaced(face)) delete errors.value[key]
}

/**
 * Sends the form. After a save that wrote the file, the form counts as saved and is read back, whether or not the
 * styles compiled. A 422 puts the server's messages at the fields, a 409 is explained by reading the file.
 */
async function save() {
  // A half choice would not be sent, and reading the file back would drop it.
  const half = Object.entries(form.value.faces).filter(([, face]) => halfPlaced(face))
  if (half.length) {
    errors.value = Object.fromEntries(half.map(([file]) => [`faces[${file}]`, HALF_PLACED]))
    outcome.value = { kind: 'refused' }
    return
  }
  saving.value = true
  errors.value = {}
  outcome.value = null
  try {
    const result = await saveDesign(change())
    // The file is written, whether or not it compiled.
    loaded.value = copy(form.value)
    uncompiled.value = !result.compiled
    // The file now declares the fonts as the folder has them, also if reading it back fails.
    if (design.value) Object.assign(design.value, { fontsChanged: false, fingerprint: result.fingerprint })
    outcome.value = result.compiled ? { kind: 'saved' } : { kind: 'uncompiled', output: result.output }
    // Read back: a file that was just placed is now a face, which the preview loads.
    await load()
  } catch (e) {
    const failure = failureOf(e)
    if (failure.status === 422) {
      errors.value = failure.errors
      outcome.value = { kind: 'refused' }
    } else if (failure.status === 409) {
      await explainConflict()
    } else {
      outcome.value = { kind: 'failed', message: failure.message }
    }
  } finally {
    saving.value = false
  }
}

const KEEP = 'Copy the changes you want to keep, then load the file again.'

/**
 * Says why the values file was not overwritten. The answer to the save does not reach the screen, so this reads the file:
 * one that cannot be read is shown in place of the form, and otherwise the form stays as it is.
 */
async function explainConflict() {
  let answer: Design
  try {
    answer = await loadDesign()
  } catch {
    outcome.value = { kind: 'conflict', message: `Nothing was saved: the values file has changed or cannot be read any more. ${KEEP}` }
    return
  }
  if (answer.readable) {
    outcome.value = { kind: 'conflict', message: `Nothing was saved: the values file has changed since this screen read it. ${KEEP}` }
  } else {
    take(answer)
    outcome.value = { kind: 'unreadable' }
  }
}

/** Puts what the file holds now in place of the form. */
async function loadAgain() {
  await load()
  if (loadFailure.value) return
  errors.value = {}
  outcome.value = null
}

// Puts the form back to what was loaded or last saved.
function reset() {
  form.value = copy(loaded.value)
  errors.value = {}
  // That the saved values did not compile, or that the file is another one now, stays true and stays shown.
  if (outcome.value?.kind !== 'uncompiled' && outcome.value?.kind !== 'conflict') outcome.value = null
}

// The definitions by group, in the order in which the server first names each group.
const groups = computed(() => {
  const definitions = design.value?.definitions ?? []
  return [...new Set(definitions.map((d) => d.group))].map((name) => ({
    name,
    title: TITLES[name] ?? name,
    definitions: definitions.filter((d) => d.group === name),
  }))
})

/**
 * The built-in fonts, then the families of the folder that have a face, or are being given one here: the server takes
 * the placing and the choice in one save.
 */
const choices = computed(() =>
  (design.value?.fonts ?? [])
    .filter(
      (font) =>
        font.builtIn ||
        font.faces.length > 0 ||
        font.unplaced.some((file) => form.value.faces[file]?.weight && form.value.faces[file]?.style),
    )
    .map((font) => ({ label: font.label, value: font.key })),
)

// The values the preview is drawn with: the form's values, and each colour row as `color-<name>`.
const previewValues = computed(() => {
  const values = { ...form.value.values }
  // A row does not take the place of a built-in colour of the same name, which the server refuses.
  for (const { name, value } of form.value.colors) values[`color-${name}`] ??= value
  return values
})
// The custom properties those values give. An optional value that is left empty shows its one as the placeholder.
const derived = computed(() => previewProperties(previewValues.value))

// A message about a colour is by position, so none stays when the rows change.
function dropColorErrors() {
  errors.value = Object.fromEntries(Object.entries(errors.value).filter(([key]) => !key.startsWith('colors[')))
}
function addColor() {
  dropColorErrors()
  form.value.colors.push({ id: ++rows, name: '', value: '' })
}
function removeColor(index: number) {
  dropColorErrors()
  form.value.colors.splice(index, 1)
}

/** The messages of a refused save that no field shows. */
const otherErrors = computed(() => {
  const shown = new Set([
    ...(design.value?.definitions ?? []).map((d) => d.name),
    ...form.value.colors.flatMap((_, index) => [`colors[${index}].name`, `colors[${index}].value`]),
    ...Object.keys(form.value.faces).map((file) => `faces[${file}]`),
  ])
  return Object.entries(errors.value).filter(([key]) => !shown.has(key))
})
</script>

<template>
  <div class="design">
    <h1>Design</h1>

    <div v-if="loadFailure" class="message">
      <UAlert color="error" variant="subtle" :title="`Could not load the design values: ${loadFailure}`" />
      <UButton v-if="!design" label="Try again" color="neutral" variant="outline" @click="load" />
    </div>
    <p v-else-if="!design" role="status">Loading…</p>

    <div v-if="design && !design.readable" class="unreadable">
      <UAlert v-if="outcome?.kind === 'unreadable'" color="error" variant="subtle" title="Nothing was saved, and the changes on this screen are gone: the values file can no longer be read." />
      <p>
        <code>{{ design.file }}</code> cannot be read as design values.
      </p>
      <ul>
        <li v-for="problem in design.problems" :key="problem">{{ problem }}</li>
      </ul>
      <pre>{{ design.content }}</pre>
      <p>Change the file so that it holds only the values this screen knows, then reload.</p>
    </div>

    <div v-else-if="design" class="columns">
      <fieldset class="form" :disabled="saving">
        <section v-for="group in groups" :key="group.name" class="group">
          <h2>{{ group.title }}</h2>
          <ValueField
            v-for="definition in group.definitions"
            :key="definition.name"
            :model-value="form.values[definition.name]"
            @update:model-value="setValue(definition.name, $event)"
            :definition="definition"
            :error="errors[definition.name]"
            :placeholder="definition.optional ? (derived[`--aq-${definition.name}`] ?? '') : undefined"
            :fonts="choices"
          />
          <SiteColors
            v-if="group.name === 'colors'"
            :colors="form.colors"
            :errors="errors"
            @change="changeColor"
            @add="addColor"
            @remove="removeColor"
          />
          <FontFiles
            v-if="group.name === 'typography'"
            :fonts="design.fonts"
            :faces="form.faces"
            :errors="errors"
            :problems="design.fontProblems"
            @change="place"
          />
        </section>
      </fieldset>

      <div class="side">
        <PreviewPanel :values="previewValues" :fonts="design.fonts" />
        <p class="estimate">Shades and text-on-color are estimates until you save. A font file placed here is not loaded until then, so the preview may show another font.</p>

        <p v-if="design.fontsChanged" class="stale">
          The fonts folder and the values file do not hold the same fonts. Save to use the fonts as they are in the folder.
        </p>

        <div class="actions">
          <span v-if="dirty" class="unsaved">Unsaved changes</span>
          <UButton label="Reset" color="neutral" variant="outline" :disabled="saving || !dirty" @click="reset" />
          <UButton label="Save" :loading="saving" :disabled="saving || (!dirty && !uncompiled && !design.fontsChanged)" @click="save" />
        </div>

        <p role="status">
          <template v-if="saving">Saving and compiling…</template>
        </p>
        <UAlert v-if="outcome?.kind === 'saved' && !dirty" color="success" variant="subtle" title="Saved and compiled" />
        <template v-if="outcome?.kind === 'uncompiled'">
          <UAlert color="error" variant="subtle" title="Saved, but the styles did not compile" />
          <pre data-test="output">{{ outcome.output }}</pre>
        </template>
        <UAlert v-if="outcome?.kind === 'refused' && Object.keys(errors).length" color="error" variant="subtle" title="Not saved: see the messages at the fields." />
        <ul v-if="otherErrors.length" class="other">
          <li v-for="[key, message] in otherErrors" :key="key">{{ key }}: {{ message }}</li>
        </ul>
        <div v-if="outcome?.kind === 'conflict'" class="message">
          <UAlert color="error" variant="subtle" :title="outcome.message" />
          <UButton label="Load the file again" color="neutral" variant="outline" :disabled="saving" @click="loadAgain" />
        </div>
        <UAlert v-if="outcome?.kind === 'failed'" color="error" variant="subtle" :title="`Could not save: ${outcome.message}`" />
      </div>
    </div>
  </div>
</template>

<!-- The admin's Tailwind classes are not part of what a module may use, so the screen brings its own rules. -->
<style scoped>
h1 {
  margin-bottom: 1rem;
  font-size: 1.5rem;
  font-weight: 700;
}
h2 {
  font-size: 1.125rem;
  font-weight: 600;
}
.message,
.unreadable {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.75rem;
}
.unreadable ul,
.other {
  list-style: disc;
  padding-left: 1.25rem;
}
.other {
  color: var(--ui-error, #b3261e);
}
pre {
  max-width: 100%;
  overflow: auto;
  padding: 0.75rem;
  border: 1px solid var(--ui-border, #d5d9de);
  border-radius: 0.375rem;
  font-size: 0.8125rem;
  white-space: pre-wrap;
}
.columns {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(24rem, 100%), 1fr));
  gap: 1.5rem;
  align-items: start;
}
.form {
  display: flex;
  flex-direction: column;
  gap: 1.5rem;
  min-width: 0;
}
.group {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding: 1rem;
  border: 1px solid var(--ui-border, #d5d9de);
  border-radius: 0.5rem;
}
.side {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  min-width: 0;
  max-height: 100vh;
  overflow: auto;
}
.estimate {
  color: var(--ui-text-muted, #5c636b);
  font-size: 0.875rem;
}
.actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 0.75rem;
}
.stale {
  font-size: 0.875rem;
}
.unsaved {
  margin-right: auto;
  font-weight: 600;
}
</style>
