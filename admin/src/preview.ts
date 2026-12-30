// The custom properties the module's Sass emits (_properties.scss), computed in the browser from the values being edited,
// so that they can be seen before they are saved. Lengths and the heading scale come out as Sass computes them. The
// shades and the text colours are left to the browser's own colour functions, which take any form of a colour; they are
// an approximation of what Sass makes.
import type { Font } from './api'

// The built-in fonts' values of font-family, the same as $_font-stacks in _tokens.scss.
const STACKS: Record<string, string> = {
  'system-sans': 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
  'system-serif': 'Georgia, "Times New Roman", serif',
  'system-mono': 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
}

// What the server takes, and nothing else: DesignValues and ColorForm say the same in Java, and the tests of both read
// one file of samples. A longer text is refused unread, since these are matched at every keystroke and the time that some
// of them take grows with the square of the length.
const MAX_LENGTH = 500
// A length in px or rem: the number and the unit are captured apart, for the arithmetic.
const LENGTH = /^(\d+(?:\.\d+)?|\.\d+)(px|rem)$/
const NUMBER = /^(\d+(?:\.\d+)?|\.\d+)$/
// A font's key: letters and digits of any script, then also spaces, underscores, dots and hyphens.
const FONT = /^[\p{L}\p{N}][\p{L}\p{N} _.-]*$/u
// One offset, blur or spread of a shadow: a bare 0, or a signed number with a unit.
const SHADOW_LENGTH = /^(?:0|[+-]?(?:\d+(?:\.\d+)?|\.\d+)(?:px|rem|em))$/
// The name of a site's own colour: lower-case letters, digits and hyphens, a letter first, 40 characters at most.
const COLOR_NAME = /^[a-z][a-z0-9-]{0,39}$/

/** The named colours of CSS. */
const NAMES = new Set(
  `
  aliceblue antiquewhite aqua aquamarine azure beige bisque black blanchedalmond blue blueviolet brown burlywood
  cadetblue chartreuse chocolate coral cornflowerblue cornsilk crimson cyan darkblue darkcyan darkgoldenrod darkgray
  darkgreen darkgrey darkkhaki darkmagenta darkolivegreen darkorange darkorchid darkred darksalmon darkseagreen
  darkslateblue darkslategray darkslategrey darkturquoise darkviolet deeppink deepskyblue dimgray dimgrey dodgerblue
  firebrick floralwhite forestgreen fuchsia gainsboro ghostwhite gold goldenrod gray green greenyellow grey honeydew
  hotpink indianred indigo ivory khaki lavender lavenderblush lawngreen lemonchiffon lightblue lightcoral lightcyan
  lightgoldenrodyellow lightgray lightgreen lightgrey lightpink lightsalmon lightseagreen lightskyblue
  lightslategray lightslategrey lightsteelblue lightyellow lime limegreen linen magenta maroon mediumaquamarine
  mediumblue mediumorchid mediumpurple mediumseagreen mediumslateblue mediumspringgreen mediumturquoise
  mediumvioletred midnightblue mintcream mistyrose moccasin navajowhite navy oldlace olive olivedrab orange
  orangered orchid palegoldenrod palegreen paleturquoise palevioletred papayawhip peachpuff peru pink plum
  powderblue purple rebeccapurple red rosybrown royalblue saddlebrown salmon sandybrown seagreen seashell sienna
  silver skyblue slateblue slategray slategrey snow springgreen steelblue tan teal thistle tomato turquoise violet
  wheat white whitesmoke yellow yellowgreen
`.trim().split(/\s+/),
)
// #rgb, #rgba, #rrggbb or #rrggbbaa.
const HEX = /^#(?:[\da-f]{3,4}|[\da-f]{6}|[\da-f]{8})$/i
// The parts of a colour function.
const N = '-?(?:\\d+(?:\\.\\d+)?|\\.\\d+)'
const PERCENTAGE = `${N}%`
const EITHER = `${N}%?`
const HUE = `${N}(?:deg|rad|grad|turn)?`
/** Three components separated by spaces, the alpha after a slash. */
const spaced = (name: string, ...parts: string[]) => new RegExp(`^${name}\\( *${parts.join(' +')}(?: */ *${EITHER})? *\\)$`)
/** Three components and the alpha, separated by commas. */
const commas = (name: string, ...parts: string[]) => new RegExp(`^${name}\\( *${parts.join(' *, *')}(?: *, *${EITHER})? *\\)$`)
// The colour functions that are taken: the modern form with spaces, and the older one with commas for rgb and hsl.
const FUNCTIONS = [
  spaced('rgba?', EITHER, EITHER, EITHER),
  spaced('hsla?', HUE, PERCENTAGE, PERCENTAGE),
  spaced('hwb', HUE, PERCENTAGE, PERCENTAGE),
  spaced('(?:ok)?lab', EITHER, EITHER, EITHER),
  spaced('(?:ok)?lch', EITHER, EITHER, HUE),
  commas('rgba?', EITHER, EITHER, EITHER),
  commas('hsla?', HUE, PERCENTAGE, PERCENTAGE),
]

// Matches a value against a pattern, but never one longer than MAX_LENGTH.
const match = (pattern: RegExp, value: string) => (value.length <= MAX_LENGTH ? pattern.exec(value) : null)

/** Whether a colour that a site adds can have this name. */
export const isColorName = (name: string) => COLOR_NAME.test(name) && !/-(?:light|dark)$/.test(name)

// Whether the value is a colour in one of the forms the server takes: a CSS name, a hex colour or a colour function.
function isColor(value: string): boolean {
  return NAMES.has(value) || [HEX, ...FUNCTIONS].some((form) => match(form, value))
}

// Whether the value is `none` or up to four box shadows separated by commas. Each is two to four lengths together,
// with at most one colour and at most one `inset` before or after them.
function isShadow(value: string): boolean {
  if (value === 'none') return true
  if (value.length > MAX_LENGTH) return false
  // The commas and spaces inside a colour function's brackets separate nothing here.
  const layers = value.split(/ *,(?![^()]*\)) */)
  return (
    layers.length <= 4 &&
    layers.every((layer) => {
      // One letter for each part: i for inset, l for a length, c for a colour, x for anything else.
      const kinds = layer
        .split(/ +(?![^()]*\))/)
        .map((part) => (part === 'inset' ? 'i' : SHADOW_LENGTH.test(part) ? 'l' : isColor(part) ? 'c' : 'x'))
        .join('')
      return /^[ic]*l{2,4}[ic]*$/.test(kinds) && !/i.*i|c.*c/.test(kinds)
    })
  )
}

// White or near-black, whichever is easier to read on the colour. In the xyz space y is the relative luminance, and
// above 0.19163 the near-black (luminance 0.0056) has the higher contrast ratio.
function textOn(color: string): string {
  const luminance = 'calc(0.0056 + 0.9944 * clamp(0, (0.19163 - y) * 100000, 1))'
  return `color(from ${color} xyz calc(0.95046 * ${luminance}) ${luminance} calc(1.08906 * ${luminance}) / 1)`
}

/**
 * The `--aq-` properties for these values. A colour of the site's own is given as `color-<name>`, beside the built-in
 * ones. A value that is not complete or not valid gives no property.
 */
export function previewProperties(values: Record<string, string>): Record<string, string> {
  const properties: Record<string, string> = {}

  /** The value as a length, times a factor. */
  function length(name: string, factor = 1): string | undefined {
    const parts = match(LENGTH, values[name] ?? '')
    // Ten decimals, as Sass prints.
    return parts ? `${Number((Number(parts[1]) * factor).toFixed(10))}${parts[2]}` : undefined
  }

  // Sets the property, unless there is no value for it.
  function set(property: string, value: string | undefined) {
    if (value !== undefined) properties[property] = value
  }

  // Each colour with its two shades and the colour of text on it.
  for (const [key, value] of Object.entries(values)) {
    const name = key.startsWith('color-') ? key.slice('color-'.length) : ''
    if (!isColorName(name) || !isColor(value)) continue
    properties[`--aq-color-${name}`] = value
    properties[`--aq-color-${name}-light`] = `color-mix(in srgb, ${value}, white 40%)`
    properties[`--aq-color-${name}-dark`] = `color-mix(in srgb, ${value}, black 30%)`
    properties[`--aq-on-${name}`] = textOn(value)
  }

  for (let step = 1; step <= 8; step++) set(`--aq-space-${step}`, length('space', step))

  // The small and large radius are half and double of the radius while they are left empty.
  set('--aq-radius-small', values['radius-small'] ? length('radius-small') : length('radius', 0.5))
  set('--aq-radius', length('radius'))
  set('--aq-radius-large', values['radius-large'] ? length('radius-large') : length('radius', 2))

  for (const [name, fallback] of [['font-text', 'system-sans'], ['font-heading', 'system-sans'], ['font-code', 'system-mono']]) {
    const font = values[name] ?? ''
    if (match(FONT, font)) set(`--aq-${name}`, STACKS[font] ?? `"${font}", ${STACKS[fallback]}`)
  }

  set('--aq-font-size', length('font-size'))
  const scale = values['heading-scale'] ?? ''
  for (let level = 1; level <= 6; level++) {
    const name = `font-size-h${level}`
    // A size that is left empty is the font size times the scale, once more for each level above h5; h5 and h6 are the
    // size of the text.
    const derived = match(NUMBER, scale) ? length('font-size', Number(scale) ** Math.max(5 - level, 0)) : undefined
    set(`--aq-${name}`, values[name] ? length(name) : derived)
  }

  set('--aq-content-width', length('content-width'))
  const shadow = values.shadow ?? ''
  if (isShadow(shadow)) properties['--aq-shadow'] = shadow
  return properties
}

/** A text as the inside of a CSS string. */
const cssText = (text: string) => text.replace(/["\\\n\r\f]/g, (c) => `\\${c.charCodeAt(0).toString(16)} `)

/**
 * Where the site is served from, which is empty unless it has a context path. The page of the screen is
 * `<context path>/cms/admin/design`. The stylesheet says `../fonts/`, which would be relative to that page here.
 */
const siteRoot = () => location.pathname.slice(0, Math.max(location.pathname.indexOf('/cms/admin/'), 0))

/** The `@font-face` rules that load the placed files of the fonts folder. */
export function fontFaceRules(fonts: Font[]): string {
  return fonts
    .filter((font) => !font.builtIn && FONT.test(font.key))
    .flatMap((font) =>
      font.faces
        .filter((face) => /^(?:[1-9]00|100 900)$/.test(face.weight) && /^(?:normal|italic)$/.test(face.style))
        .map((face) => {
          const url = `${siteRoot()}/fonts/${face.file.split('/').map(encodeURIComponent).join('/')}`
          return (
            `@font-face { font-family: "${cssText(font.key)}"; font-style: ${face.style}; ` +
            `font-weight: ${face.weight}; font-display: swap; src: url("${cssText(url)}") format("woff2"); }`
          )
        }),
    )
    .join('\n')
}
