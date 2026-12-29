// The custom properties the module's Sass emits (_properties.scss), computed in the browser from the values being edited,
// so that they can be seen before they are saved. Lengths and the heading scale come out as Sass computes them. The
// shades and the text colours are left to the browser's own colour functions, which take any form of a colour; they are
// an approximation of what Sass makes.
import type { Font } from './api'

const STACKS: Record<string, string> = {
  'system-sans': 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
  'system-serif': 'Georgia, "Times New Roman", serif',
  'system-mono': 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
}

// Each is matched against the whole value, as the server does it.
const LENGTH = /^(\d+(?:\.\d+)?|\.\d+)(px|rem)$/
const NUMBER = /^(\d+(?:\.\d+)?|\.\d+)$/
const FONT = /^[\p{L}\p{N}][\p{L}\p{N} _.-]*$/u
const COLOUR = /^(?:#(?:[\da-f]{3,4}|[\da-f]{6}|[\da-f]{8})|[a-z]+|(?:rgba?|hsla?|hwb|(?:ok)?lab|(?:ok)?lch)\([-\da-z., /%]*\))$/i
const SHADOW_LENGTH = /^(?:0|[+-]?(?:\d+(?:\.\d+)?|\.\d+)(?:px|rem|em))$/
/** The name of a colour a site adds. */
export const COLOUR_NAME = /^[a-z][a-z0-9-]{0,39}$/

function isColour(value: string): boolean {
  // The browser, where it can say, knows which words are colours and what a function may hold.
  return COLOUR.test(value) && (globalThis.CSS?.supports?.('color', value) ?? true)
}

function isShadow(value: string): boolean {
  if (value === 'none') return true
  // The commas and spaces inside a colour function's brackets separate nothing here.
  return value.split(/ *,(?![^()]*\)) */).every((layer) => {
    const kinds = layer
      .split(/ +(?![^()]*\))/)
      .map((part) => (part === 'inset' ? 'i' : SHADOW_LENGTH.test(part) ? 'l' : isColour(part) ? 'c' : 'x'))
      .join('')
    return /^[ic]*l{2,4}[ic]*$/.test(kinds)
  })
}

// White or near-black, whichever is easier to read on the colour. In the xyz space y is the relative luminance, and
// above 0.19163 the near-black (luminance 0.0056) has the higher contrast ratio.
function textOn(colour: string): string {
  const luminance = 'calc(0.0056 + 0.9944 * clamp(0, (0.19163 - y) * 100000, 1))'
  return `color(from ${colour} xyz calc(0.95046 * ${luminance}) ${luminance} calc(1.08906 * ${luminance}) / 1)`
}

/**
 * The `--aq-` properties for these values. A colour of the site's own is given as `color-<name>`, beside the built-in
 * ones. A value that is not complete or not valid gives no property.
 */
export function previewProperties(values: Record<string, string>): Record<string, string> {
  const properties: Record<string, string> = {}

  /** The value as a length, times a factor. */
  function length(name: string, factor = 1): string | undefined {
    const match = LENGTH.exec(values[name] ?? '')
    // Ten decimals, as Sass prints.
    return match ? `${Number((Number(match[1]) * factor).toFixed(10))}${match[2]}` : undefined
  }

  function set(property: string, value: string | undefined) {
    if (value !== undefined) properties[property] = value
  }

  for (const [key, value] of Object.entries(values)) {
    const name = key.startsWith('color-') ? key.slice('color-'.length) : ''
    if (!COLOUR_NAME.test(name) || !isColour(value)) continue
    properties[`--aq-color-${name}`] = value
    properties[`--aq-color-${name}-light`] = `color-mix(in srgb, ${value}, white 40%)`
    properties[`--aq-color-${name}-dark`] = `color-mix(in srgb, ${value}, black 30%)`
    properties[`--aq-on-${name}`] = textOn(value)
  }

  for (let step = 1; step <= 8; step++) set(`--aq-space-${step}`, length('space', step))

  set('--aq-radius-small', values['radius-small'] ? length('radius-small') : length('radius', 0.5))
  set('--aq-radius', length('radius'))
  set('--aq-radius-large', values['radius-large'] ? length('radius-large') : length('radius', 2))

  for (const [name, fallback] of [['font-text', 'system-sans'], ['font-heading', 'system-sans'], ['font-code', 'system-mono']]) {
    const font = values[name] ?? ''
    if (FONT.test(font)) set(`--aq-${name}`, STACKS[font] ?? `"${font}", ${STACKS[fallback]}`)
  }

  set('--aq-font-size', length('font-size'))
  const scale = values['heading-scale'] ?? ''
  for (let level = 1; level <= 6; level++) {
    const name = `font-size-h${level}`
    const derived = NUMBER.test(scale) ? length('font-size', Number(scale) ** Math.max(5 - level, 0)) : undefined
    set(`--aq-${name}`, values[name] ? length(name) : derived)
  }

  set('--aq-content-width', length('content-width'))
  const shadow = values.shadow ?? ''
  if (isShadow(shadow)) properties['--aq-shadow'] = shadow
  return properties
}

/** A text as the inside of a CSS string. */
const cssText = (text: string) => text.replace(/["\\\n\r\f]/g, (c) => `\\${c.charCodeAt(0).toString(16)} `)

/** The `@font-face` rules that load the placed files of the fonts folder. */
export function fontFaceRules(fonts: Font[]): string {
  return fonts
    .filter((font) => !font.builtIn && FONT.test(font.key))
    .flatMap((font) =>
      font.faces
        .filter((face) => /^(?:[1-9]00|100 900)$/.test(face.weight) && /^(?:normal|italic)$/.test(face.style))
        .map((face) => {
          const url = `/fonts/${face.file.split('/').map(encodeURIComponent).join('/')}`
          return (
            `@font-face { font-family: "${cssText(font.key)}"; font-style: ${face.style}; ` +
            `font-weight: ${face.weight}; font-display: swap; src: url("${cssText(url)}") format("woff2"); }`
          )
        }),
    )
    .join('\n')
}
