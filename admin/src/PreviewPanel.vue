<script setup lang="ts">
// Samples drawn with the custom properties of the values being edited, and with nothing else: the properties are set on
// this panel only, so the admin app keeps its own look.
import { computed, onBeforeUnmount, watchEffect } from 'vue'
import type { Font } from './api'
import { fontFaceRules, isColorName, previewProperties } from './preview'

const props = defineProps<{
  /** The values by name; a colour of the site's own is `color-<name>`. */
  values: Record<string, string>
  /** The fonts as the server last answered them; the placed files of the folder's families are loaded. */
  fonts: Font[]
}>()

const properties = computed(() => previewProperties(props.values))
// The names of the colours to show a swatch of: the built-in ones and the site's own, where the name is a valid one.
const colors = computed(() =>
  Object.keys(props.values)
    .filter((key) => key.startsWith('color-'))
    .map((key) => key.slice('color-'.length))
    .filter(isColorName),
)

// The fonts of the folder, for as long as the panel is shown. A rule for a font that no sample uses loads nothing.
const faces = document.createElement('style')
faces.setAttribute('data-aq-preview', '')
document.head.appendChild(faces)
watchEffect(() => (faces.textContent = fontFaceRules(props.fonts)))
onBeforeUnmount(() => faces.remove())
</script>

<template>
  <section class="aq-preview" aria-label="Preview" :style="properties">
    <h1>Heading one</h1>
    <h2>Heading two</h2>
    <h3>Heading three</h3>
    <p>Body text with <a href="#" @click.prevent>a link</a> and <code>code</code>.</p>
    <pre><code>const sample = 'a code block'</code></pre>
    <div class="buttons">
      <button type="button" class="primary">Button</button>
      <button type="button" class="secondary">Secondary</button>
    </div>
    <div class="card">A card: its border, radius and shadow.</div>
    <ul class="swatches">
      <li
        v-for="name in colors"
        :key="name"
        :data-color="name"
        :style="{ backgroundColor: `var(--aq-color-${name})`, color: `var(--aq-on-${name})` }"
      >
        <span>{{ name }}</span>
        <span class="shade" aria-hidden="true" :style="{ backgroundColor: `var(--aq-color-${name}-light)` }" />
        <span class="shade" aria-hidden="true" :style="{ backgroundColor: `var(--aq-color-${name}-dark)` }" />
      </li>
    </ul>
  </section>
</template>

<style scoped>
/* The frame belongs to the screen, not to the samples: its edge, corners and padding stay as they are whatever the
   values say. Only the page's own background and text colour show through it. */
.aq-preview {
  padding: 1.5rem;
  overflow: auto;
  font-family: var(--aq-font-text);
  font-size: var(--aq-font-size);
  font-weight: 400;
  line-height: 1.5;
  letter-spacing: normal;
  color: var(--aq-color-text);
  background-color: var(--aq-color-background);
  border: 1px solid var(--ui-border, #d5d9de);
  border-radius: 0.5rem;
}
h1,
h2,
h3 {
  margin: 0 0 var(--aq-space-1);
  font-family: var(--aq-font-heading);
  font-weight: 700;
  line-height: 1.2;
}
h1 {
  font-size: var(--aq-font-size-h1);
}
h2 {
  font-size: var(--aq-font-size-h2);
}
h3 {
  font-size: var(--aq-font-size-h3);
}
p {
  margin: 0 0 var(--aq-space-2);
}
a {
  color: var(--aq-color-primary);
  text-decoration: underline;
}
a:hover {
  color: var(--aq-color-primary-dark);
}
code {
  font-family: var(--aq-font-code);
  font-size: 1em;
}
pre {
  margin: 0 0 var(--aq-space-2);
  padding: var(--aq-space-2);
  overflow: auto;
  border: 1px solid var(--aq-color-border);
  border-radius: var(--aq-radius);
}
.buttons {
  display: flex;
  flex-wrap: wrap;
  gap: var(--aq-space-2);
  margin-bottom: var(--aq-space-3);
}
button {
  padding: var(--aq-space-1) var(--aq-space-2);
  font: inherit;
  border: 0;
  border-radius: var(--aq-radius-small);
}
.primary {
  color: var(--aq-on-primary);
  background-color: var(--aq-color-primary);
}
.secondary {
  color: var(--aq-on-secondary);
  background-color: var(--aq-color-secondary);
}
.card {
  margin-bottom: var(--aq-space-3);
  padding: var(--aq-space-3);
  border: 1px solid var(--aq-color-border);
  border-radius: var(--aq-radius-large);
  box-shadow: var(--aq-shadow);
}
.swatches {
  display: flex;
  flex-wrap: wrap;
  gap: var(--aq-space-1);
  margin: 0;
  padding: 0;
  list-style: none;
}
.swatches li {
  display: flex;
  align-items: center;
  gap: var(--aq-space-1);
  padding: var(--aq-space-1);
  border: 1px solid var(--aq-color-border);
  border-radius: var(--aq-radius-small);
}
.shade {
  width: 1rem;
  height: 1rem;
  border-radius: var(--aq-radius-small);
}
</style>
