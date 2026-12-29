import { describe, expect, it, vi } from 'vitest'
import { fontFaceRules, previewProperties } from './preview'
import { defaultValues } from './testData'

const values = (changes: Record<string, string> = {}) => ({ ...defaultValues(), ...changes })

describe('previewProperties', () => {
  it('spacingFollowsTheBaseStep', () => {
    const properties = previewProperties(values({ space: '0.5rem' }))
    expect([1, 2, 3, 4, 5, 6, 7, 8].map((step) => properties[`--aq-space-${step}`])).toEqual([
      '0.5rem', '1rem', '1.5rem', '2rem', '2.5rem', '3rem', '3.5rem', '4rem',
    ])
  })

  it('radiusIsHalvedAndDoubled', () => {
    const properties = previewProperties(values({ radius: '6px' }))
    expect(properties['--aq-radius-small']).toBe('3px')
    expect(properties['--aq-radius']).toBe('6px')
    expect(properties['--aq-radius-large']).toBe('12px')
  })

  it('headingSizesFollowTheScale', () => {
    const properties = previewProperties(values({ 'font-size': '16px', 'heading-scale': '1.25' }))
    expect([1, 2, 3, 4, 5, 6].map((level) => properties[`--aq-font-size-h${level}`])).toEqual([
      '39.0625px', '31.25px', '25px', '20px', '16px', '16px',
    ])
    expect(properties['--aq-font-size']).toBe('16px')
  })

  it('aSetRadiusOrHeadingSizeWinsOverTheDerivedOne', () => {
    const properties = previewProperties(
      values({ 'radius-small': '1px', 'radius-large': '99px', 'font-size-h2': '2rem', 'font-size-h6': '10px' }),
    )
    expect(properties['--aq-radius-small']).toBe('1px')
    expect(properties['--aq-radius-large']).toBe('99px')
    expect(properties['--aq-font-size-h2']).toBe('2rem')
    expect(properties['--aq-font-size-h6']).toBe('10px')
    expect(properties['--aq-font-size-h1']).toBe('39.0625px')
  })

  it('aChosenFolderFontComesFirstInTheStack', () => {
    const properties = previewProperties(values({ 'font-text': 'Open Sans', 'font-code': 'Mono One' }))
    expect(properties['--aq-font-text']).toBe('"Open Sans", system-ui, -apple-system, "Segoe UI", Roboto, sans-serif')
    expect(properties['--aq-font-code']).toBe('"Mono One", ui-monospace, SFMono-Regular, Menlo, Consolas, monospace')
    expect(properties['--aq-font-heading']).toBe('system-ui, -apple-system, "Segoe UI", Roboto, sans-serif')
  })

  it('gives every colour its four properties', () => {
    const properties = previewProperties(values())
    for (const name of ['primary', 'secondary', 'text', 'background', 'border', 'success', 'warning', 'error']) {
      expect(properties[`--aq-color-${name}`]).toBe(defaultValues()[`color-${name}`])
      expect(properties[`--aq-color-${name}-light`]).toContain('color-mix(')
      expect(properties[`--aq-color-${name}-dark`]).toContain('color-mix(')
      expect(properties[`--aq-on-${name}`]).toContain(`from ${defaultValues()[`color-${name}`]} xyz`)
    }
    expect(properties['--aq-content-width']).toBe('72rem')
    expect(properties['--aq-shadow']).toBe('0 1px 3px rgb(0 0 0 / 0.12)')
  })

  it('aSitesColourGetsItsFourProperties', () => {
    const properties = previewProperties(values({ 'color-brand-accent': '#e07a1f' }))
    expect(properties['--aq-color-brand-accent']).toBe('#e07a1f')
    expect(properties['--aq-color-brand-accent-light']).toBe('color-mix(in srgb, #e07a1f, white 40%)')
    expect(properties['--aq-color-brand-accent-dark']).toBe('color-mix(in srgb, #e07a1f, black 30%)')
    expect(properties['--aq-on-brand-accent']).toContain('from #e07a1f xyz')
  })

  it.each(['rebeccapurple', 'rgb(10 20 30 / 0.5)', 'hsl(120deg, 50%, 40%)', 'oklch(0.6 0.1 200)'])(
    'aColourThatIsNotHexStillPreviews (%s)',
    (colour) => {
      const properties = previewProperties(values({ 'color-primary': colour }))
      expect(properties['--aq-color-primary']).toBe(colour)
      expect(properties['--aq-color-primary-light']).toBe(`color-mix(in srgb, ${colour}, white 40%)`)
      expect(properties['--aq-on-primary']).toContain(`from ${colour} xyz`)
    },
  )

  it('asks the browser which words are colours, where it can', () => {
    vi.stubGlobal('CSS', { supports: (_: string, value: string) => value !== 'blu' })
    const properties = previewProperties(values({ 'color-primary': 'blu', 'color-secondary': 'blue' }))
    vi.unstubAllGlobals()
    expect(properties).not.toHaveProperty(['--aq-color-primary'])
    expect(properties['--aq-color-secondary']).toBe('blue')
  })

  it('yields no property for a half-typed value, and does not throw', () => {
    const properties = previewProperties(
      values({
        'color-primary': '#2f', 'color-secondary': 'rgb(1 2', space: '8p', radius: '', 'font-size': '1.',
        'heading-scale': '', 'content-width': 'url(x)', shadow: '0 1px 3px rgb(0', 'font-text': '"; x',
        'color-Bad Name': '#fff',
      }),
    )
    for (const name of [
      '--aq-color-primary', '--aq-color-primary-light', '--aq-on-primary', '--aq-color-secondary', '--aq-space-1',
      '--aq-radius', '--aq-radius-small', '--aq-font-size', '--aq-font-size-h1', '--aq-content-width', '--aq-shadow',
      '--aq-font-text', '--aq-color-Bad Name',
    ]) {
      expect(properties).not.toHaveProperty([name])
    }
    expect(previewProperties({})).toEqual({})
  })
})

describe('fontFaceRules', () => {
  const font = (key: string, builtIn: boolean, faces: { weight: string; style: string; file: string }[]) =>
    ({ key, label: key, builtIn, faces, unplaced: [], problems: [], clashed: [] })

  it('loads each face of each family of the folder, and encodes the file name', () => {
    const rules = fontFaceRules([
      font('system-sans', true, []),
      font('Inter', false, [{ weight: '100 900', style: 'italic', file: 'Inter/Inter "v2"#.woff2' }]),
    ])
    expect(rules).toBe(
      '@font-face { font-family: "Inter"; font-style: italic; font-weight: 100 900; font-display: swap; ' +
        'src: url("/fonts/Inter/Inter%20%22v2%22%23.woff2") format("woff2"); }',
    )
  })

  it('leaves out what is not a family name, a weight and a style', () => {
    expect(
      fontFaceRules([
        font('a"}', false, [{ weight: '400', style: 'normal', file: 'a/a.woff2' }]),
        font('A', false, [{ weight: '400}', style: 'normal', file: 'A/a.woff2' }]),
      ]),
    ).toBe('')
  })
})
