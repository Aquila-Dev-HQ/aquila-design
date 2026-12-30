// What the server answers, for the tests.
import type { Definition, Design, Kind } from './api'

const definition = (name: string, group: string, label: string, kind: Kind, defaultValue: string): Definition =>
  ({ name, group, label, kind, defaultValue, optional: defaultValue === '' })

/** The definitions of the values, as the server lists them. An optional one has no default value. */
export function definitions(): Definition[] {
  const color = (name: string, label: string, value: string) => definition(`color-${name}`, 'colors', label, 'color', value)
  return [
    color('primary', 'Primary', '#2f5d8a'),
    color('secondary', 'Secondary', '#6b4f9e'),
    color('text', 'Text', '#1c1f23'),
    color('background', 'Background', '#ffffff'),
    color('border', 'Border', '#d5d9de'),
    color('success', 'Success', '#2e7d32'),
    color('warning', 'Warning', '#b26a00'),
    color('error', 'Error', '#b3261e'),
    definition('space', 'spacing', 'Space', 'length', '8px'),
    definition('radius', 'radius', 'Radius', 'length', '4px'),
    definition('radius-small', 'radius', 'Small radius', 'length', ''),
    definition('radius-large', 'radius', 'Large radius', 'length', ''),
    definition('font-text', 'typography', 'Text font', 'font', 'system-sans'),
    definition('font-heading', 'typography', 'Heading font', 'font', 'system-sans'),
    definition('font-code', 'typography', 'Code font', 'font', 'system-mono'),
    definition('font-size', 'typography', 'Font size', 'length', '16px'),
    definition('heading-scale', 'typography', 'Heading scale', 'number', '1.25'),
    ...[1, 2, 3, 4, 5, 6].map((level) => definition(`font-size-h${level}`, 'typography', `Heading ${level} size`, 'length', '')),
    definition('content-width', 'layout', 'Content width', 'length', '72rem'),
    definition('breakpoint-small', 'layout', 'Small breakpoint', 'length', '36rem'),
    definition('breakpoint-medium', 'layout', 'Medium breakpoint', 'length', '48rem'),
    definition('breakpoint-large', 'layout', 'Large breakpoint', 'length', '64rem'),
    definition('breakpoint-xlarge', 'layout', 'Extra large breakpoint', 'length', '80rem'),
    definition('shadow', 'shadows', 'Shadow', 'shadow', '0 1px 3px rgb(0 0 0 / 0.12)'),
  ]
}

/** Every value by name, at its default. */
export const defaultValues = (): Record<string, string> =>
  Object.fromEntries(definitions().map((d) => [d.name, d.defaultValue]))

/** A readable design with the default values and the built-in fonts only, and `changes` over it. */
export function design(changes: Partial<Design> = {}): Design {
  const builtIn = (key: string, label: string) => ({ key, label, builtIn: true, faces: [], unplaced: [], problems: [], clashed: [] })
  return {
    readable: true,
    problems: [],
    content: null,
    file: 'src/main/sass/_values.scss',
    fingerprint: 'as loaded',
    values: defaultValues(),
    colors: [],
    definitions: definitions(),
    fonts: [builtIn('system-sans', 'System sans-serif'), builtIn('system-serif', 'System serif'), builtIn('system-mono', 'System monospace')],
    fontProblems: [],
    fontsChanged: false,
    ...changes,
  }
}

/** A family with a placed file and one that says nothing, and a family with no placed file. */
export function folderFonts(): Design['fonts'] {
  return [
    ...design().fonts,
    {
      key: 'Inter', label: 'Inter', builtIn: false,
      faces: [{ weight: '700', style: 'normal', file: 'Inter/Inter-Bold.woff2' }],
      unplaced: ['Inter/Inter.woff2'], problems: ['Inter has a problem.'], clashed: [],
    },
    { key: 'Odd', label: 'Odd', builtIn: false, faces: [], unplaced: ['Odd/Odd.woff2'], problems: [], clashed: [] },
  ]
}
