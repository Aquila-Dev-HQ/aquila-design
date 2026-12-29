import { afterEach, describe, expect, it } from 'vitest'
import { fontFaceRules, previewProperties } from './preview'
import { defaultValues } from './testData'
// The server's tests read the same file.
import samples from '../../src/test/resources/value-samples.json'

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

  describe('takes and refuses what a save does', () => {
    const { names, colours, shadows } = samples
    it.each([
      ['color-primary', '--aq-color-primary', [...names, ...colours.accepted], colours.refused],
      ['shadow', '--aq-shadow', shadows.accepted, shadows.refused],
    ])('%s', (name, property, accepted, refused) => {
      for (const value of accepted) expect(previewProperties(values({ [name]: value }))[property], value).toBe(value)
      for (const value of refused) expect(previewProperties(values({ [name]: value })), value).not.toHaveProperty([property])
    })

    it('a value that is too long', () => {
      const zeros = '0'.repeat(500)
      const properties = previewProperties(
        values({
          'color-primary': `rgb(1 2 3${' '.repeat(500)})`, space: `${zeros}8px`, 'radius-small': `${zeros}8px`,
          'heading-scale': `1.${zeros}`, shadow: `0${' '.repeat(500)}0`, 'font-text': 'a'.repeat(501),
        }),
      )
      for (const name of ['color-primary', 'space-1', 'radius-small', 'font-size-h1', 'shadow', 'font-text']) {
        expect(properties).not.toHaveProperty([`--aq-${name}`])
      }
      expect(previewProperties(values({ space: `${'0'.repeat(497)}8px` }))['--aq-space-1']).toBe('8px')

      const start = performance.now()
      previewProperties(values({ shadow: ' '.repeat(100_000) }))
      expect(performance.now() - start).toBeLessThan(200)
    })

    it('a colour named like a shade', () => {
      const properties = previewProperties(values({ 'color-primary-light': '#000000', 'color-accent-dark': '#000000' }))
      expect(properties['--aq-color-primary-light']).toContain('color-mix(')
      expect(properties).not.toHaveProperty(['--aq-color-accent-dark'])
      expect(properties).not.toHaveProperty(['--aq-on-primary-light'])
    })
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
  afterEach(() => history.replaceState(null, '', '/'))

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

  it('loads the fonts from where the site is, also below a context path', () => {
    const url = () => /url\("([^"]*)"\)/.exec(fontFaceRules([font('A', false, [{ weight: '400', style: 'normal', file: 'A/a.woff2' }])]))?.[1]
    for (const [page, expected] of [
      ['/cms/admin/design', '/fonts/A/a.woff2'],
      ['/cms/admin/design/', '/fonts/A/a.woff2'],
      ['/shop/cms/admin/design', '/shop/fonts/A/a.woff2'],
      ['/a%20b/c/cms/admin/design', '/a%20b/c/fonts/A/a.woff2'],
    ]) {
      history.replaceState(null, '', page)
      expect(url(), page).toBe(expected)
    }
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
