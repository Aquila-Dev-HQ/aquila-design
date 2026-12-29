import { flushPromises, mount, type DOMWrapper, type VueWrapper } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DesignScreen from './DesignScreen.vue'
import { components } from './testStubs'
import { defaultValues, definitions, design, folderFonts } from './testData'
import type { Design } from './api'

const api = vi.fn()
const mounted: VueWrapper[] = []

/** The screen, against a server that answers every GET with `answer`. */
async function open(answer: Design = design(), saved: unknown = { compiled: true, output: '', fingerprint: 'as saved' }) {
  api.mockImplementation((method: string) =>
    method === 'GET' ? Promise.resolve(structuredClone(answer)) : saved instanceof Error ? Promise.reject(saved) : Promise.resolve(saved),
  )
  window.AquilaAdmin = { version: 2, api } as unknown as typeof window.AquilaAdmin
  const w = mount(DesignScreen, { global: { components } })
  mounted.push(w)
  await flushPromises()
  return w
}

const refusal = (status: number, errors: Record<string, string> = {}) =>
  Object.assign(new Error('Refused'), { status, detail: 'Refused', errors })

/** The field (label, control, messages) with this label, inside `scope`. */
type Scope = Pick<DOMWrapper<Element>, 'findAll'>
function field(scope: Scope, label: string) {
  const found = scope.findAll('[data-test="field"]').find((f) => f.find('label').text() === label)
  if (!found) throw new Error(`no field ${label}`)
  return found
}
const box = (scope: Scope, label: string) => field(scope, label).get('input, select')
const valueOf = (w: VueWrapper, label: string) => (box(w, label).element as HTMLInputElement).value
const button = (w: VueWrapper, text: string) => w.findAll('button').find((b) => b.text() === text)!
const property = (w: VueWrapper, name: string) => (w.get('.aq-preview').element as HTMLElement).style.getPropertyValue(name)
const sent = () => api.mock.calls.find(([method]) => method === 'PUT')![2]

async function save(w: VueWrapper) {
  await button(w, 'Save').trigger('click')
  await flushPromises()
}

afterEach(() => {
  mounted.splice(0).forEach((w) => w.unmount())
  api.mockReset()
})

describe('DesignScreen', () => {
  it('showsAControlForEveryDefinition', async () => {
    const w = await open()

    for (const definition of definitions()) {
      const control = box(w, definition.label)
      expect(control.element.tagName, definition.name).toBe(definition.kind === 'font' ? 'SELECT' : 'INPUT')
      expect(field(w, definition.label).get('label').attributes('for')).toBe(control.attributes('id'))
    }
    expect(w.findAll('h2').map((h) => h.text()).slice(0, 6)).toEqual([
      'Colours', 'Spacing', 'Corner radius', 'Typography', 'Layout', 'Shadows',
    ])
    expect(api).toHaveBeenCalledExactlyOnceWith('GET', '/design')
    expect(w.text()).toContain('Shades and text-on-colour are estimates until you save. A font file placed here is not loaded until then, so the preview may show another font.')
    expect(w.text()).not.toContain('Unsaved changes')
    expect(button(w, 'Save').attributes('disabled')).toBeDefined()
  })

  it('previewChangesBeforeSaving', async () => {
    const w = await open()

    await box(w, 'Space').setValue('10px')
    await box(w, 'Primary').setValue('#000000')

    expect(property(w, '--aq-space-2')).toBe('20px')
    expect(property(w, '--aq-color-primary')).toBe('#000000')
    expect(w.text()).toContain('Unsaved changes')
    expect(button(w, 'Save').attributes('disabled')).toBeUndefined()
    expect(api).toHaveBeenCalledTimes(1)
  })

  it('saveSendsEveryValue', async () => {
    const w = await open(design({ colors: [{ name: 'accent', value: '#e07a1f' }], fonts: folderFonts() }))
    let finish = (_: unknown) => {}
    await box(w, 'Space').setValue('10px')
    api.mockImplementationOnce(() => new Promise((resolve) => (finish = resolve)))

    await button(w, 'Save').trigger('click')

    expect(button(w, 'Save').attributes('disabled')).toBeDefined()
    expect(w.text()).toContain('Saving and compiling')
    expect(w.get('fieldset').attributes('disabled')).toBeDefined()
    finish({ compiled: true, output: '' })
    await flushPromises()

    expect(sent()).toEqual({
      fingerprint: 'as loaded',
      values: { ...defaultValues(), space: '10px' },
      colors: [{ name: 'accent', value: '#e07a1f' }],
      faces: { 'Inter/Inter-Bold.woff2': { weight: '700', style: 'normal' } },
    })
    expect(api.mock.calls.map(([method]) => method)).toEqual(['GET', 'PUT', 'GET'])
  })

  it('shows that it saved and takes what was saved as loaded', async () => {
    const w = await open()
    await box(w, 'Space').setValue('10px')
    api.mockResolvedValueOnce({ compiled: true, output: '' }).mockResolvedValueOnce(design({ values: { ...defaultValues(), space: '10px' } }))

    await save(w)

    expect(w.text()).toContain('Saved and compiled')
    expect(w.text()).not.toContain('Unsaved changes')
    expect(valueOf(w, 'Space')).toBe('10px')
    expect(button(w, 'Save').attributes('disabled')).toBeDefined()
  })

  it('keeps what was saved when it cannot be read back', async () => {
    const w = await open()
    await box(w, 'Space').setValue('10px')
    api.mockResolvedValueOnce({ compiled: true, output: '' }).mockRejectedValueOnce(refusal(500))

    await save(w)

    expect(w.text()).toContain('Saved and compiled')
    expect(w.text()).not.toContain('Unsaved changes')
    expect(valueOf(w, 'Space')).toBe('10px')
  })

  it('aFailedCompileShowsSassesOutput', async () => {
    const output = 'Error: <b>Undefined variable.</b>'
    const w = await open(design(), { compiled: false, output })
    await box(w, 'Space').setValue('10px')

    await save(w)

    expect(w.text()).toContain('Saved, but the styles did not compile')
    expect(w.get('[data-test="output"]').element.tagName).toBe('PRE')
    expect(w.get('[data-test="output"]').text()).toBe(output)
    expect(w.find('b').exists()).toBe(false)
  })

  it('fieldErrorsFromA422AreShownAtTheirFields', async () => {
    const w = await open(design(), refusal(422, { space: 'must be a length', 'font-text': 'is not on offer', colour: 'is not a value' }))
    await box(w, 'Space').setValue('8')

    await save(w)

    expect(field(w, 'Space').get('[data-test="error"]').text()).toBe('must be a length')
    expect(field(w, 'Text font').get('[data-test="error"]').text()).toBe('is not on offer')
    expect(field(w, 'Radius').find('[data-test="error"]').exists()).toBe(false)
    expect(w.text()).toContain('Not saved')
    expect(w.text()).toContain('colour: is not a value')
    expect(valueOf(w, 'Space')).toBe('8')
    expect(w.text()).toContain('Unsaved changes')
  })

  it('shows any other failure of a save and keeps the form', async () => {
    const w = await open(design(), refusal(500))
    await box(w, 'Space').setValue('10px')

    await save(w)

    expect(w.text()).toContain('Could not save: Refused')
    expect(valueOf(w, 'Space')).toBe('10px')
    expect(button(w, 'Save').attributes('disabled')).toBeUndefined()
  })

  it('savesTwiceInARowAlsoWhenTheFirstCannotBeReadBack', async () => {
    const w = await open()
    await box(w, 'Space').setValue('10px')
    api.mockResolvedValueOnce({ compiled: true, output: '', fingerprint: 'first save' }).mockRejectedValueOnce(refusal(500))
    await save(w)
    await box(w, 'Space').setValue('12px')
    await save(w)

    const puts = api.mock.calls.filter(([method]) => method === 'PUT')
    expect(puts.map(([, , change]) => change.fingerprint)).toEqual(['as loaded', 'first save'])
  })

  it('shows the file when a save finds it can no longer be read', async () => {
    const w = await open()
    await box(w, 'Space').setValue('10px')
    api.mockRejectedValueOnce(refusal(409)).mockResolvedValueOnce(
      design({ readable: false, problems: ['Unknown value $x.'], content: '$x: 1;', values: null, colors: null }),
    )

    await save(w)

    expect(w.get('[role="alert"]').text()).toBe('Nothing was saved, and the changes on this screen are gone: the values file can no longer be read.')
    expect(w.text()).toContain('Unknown value $x.')
    expect(w.find('input').exists()).toBe(false)
  })

  it('aFileChangedSinceItWasReadIsNotOverwrittenAndTheFormStays', async () => {
    const message = 'Nothing was saved: the values file has changed since this screen read it. Copy the changes you want to keep, then load the file again.'
    const w = await open()
    const byHand = () => design({ values: { ...defaultValues(), space: '99px' }, colors: [{ name: 'accent', value: 'red' }], fingerprint: 'by hand' })
    await box(w, 'Space').setValue('10px')
    api.mockRejectedValueOnce(refusal(409)).mockResolvedValueOnce(byHand())
    await save(w)

    const alerts = () => w.findAll('[role="alert"]').map((alert) => alert.text())
    expect(alerts()).toEqual([message])
    expect(valueOf(w, 'Space')).toBe('10px')
    expect(w.findAll('[data-test="colour"]')).toHaveLength(0)
    expect(w.text()).toContain('Unsaved changes')

    // Saving again is refused again: the screen still says what it had read.
    api.mockRejectedValueOnce(refusal(409)).mockResolvedValueOnce(byHand())
    await save(w)
    const puts = api.mock.calls.filter(([method]) => method === 'PUT')
    expect(puts.map(([, , change]) => change.fingerprint)).toEqual(['as loaded', 'as loaded'])

    // Going back to what was read does not make it what the file holds.
    await button(w, 'Reset').trigger('click')
    expect(alerts()).toEqual([message])

    api.mockResolvedValueOnce(byHand())
    await button(w, 'Load the file again').trigger('click')
    await flushPromises()
    expect(alerts()).toEqual([])
    expect(valueOf(w, 'Space')).toBe('99px')
    expect(w.findAll('[data-test="colour"]')).toHaveLength(1)

    await box(w, 'Space').setValue('10px')
    await save(w)
    expect(api.mock.calls.filter(([method]) => method === 'PUT')[2][2].fingerprint).toBe('by hand')
  })

  it('says that nothing was saved when the file cannot be read again after a refusal', async () => {
    const w = await open()
    await box(w, 'Space').setValue('10px')
    api.mockRejectedValueOnce(refusal(409)).mockRejectedValueOnce(refusal(500))

    await save(w)

    expect(w.findAll('[role="alert"]').map((alert) => alert.text())).toEqual([
      'Nothing was saved: the values file has changed or cannot be read any more. Copy the changes you want to keep, then load the file again.',
    ])
    expect(valueOf(w, 'Space')).toBe('10px')
    expect(button(w, 'Load the file again').exists()).toBe(true)
  })

  it('anUnreadableFileShowsTheFileAndNoSave', async () => {
    const content = '$color-primary: darken(red, 10%);\n<img src=x>'
    const w = await open(design({ readable: false, problems: ['$color-primary is an expression.'], content, values: null, colors: null }))

    expect(w.text()).toContain('src/main/sass/_values.scss')
    expect(w.findAll('li').map((li) => li.text())).toEqual(['$color-primary is an expression.'])
    expect(w.get('pre').text()).toBe(content)
    expect(w.find('img').exists()).toBe(false)
    expect(w.text()).toContain('Change the file so that it holds only the values this screen knows, then reload.')
    expect(w.find('input').exists()).toBe(false)
    expect(w.find('button').exists()).toBe(false)
  })

  it('says so when the values cannot be loaded, and tries again', async () => {
    api.mockRejectedValueOnce(refusal(500)).mockResolvedValue(design())
    window.AquilaAdmin = { version: 2, api } as unknown as typeof window.AquilaAdmin
    const w = mount(DesignScreen, { global: { components } })
    mounted.push(w)
    await flushPromises()
    expect(w.text()).toContain('Could not load the design values: Refused')

    await button(w, 'Try again').trigger('click')
    await flushPromises()

    expect(valueOf(w, 'Space')).toBe('8px')
  })

  it('resetRestoresWhatWasLoaded', async () => {
    const w = await open(design({ colors: [{ name: 'accent', value: '#e07a1f' }] }), refusal(422, { space: 'no' }))
    await box(w, 'Space').setValue('10px')
    await button(w, 'Remove').trigger('click')
    await save(w)

    await button(w, 'Reset').trigger('click')

    expect(valueOf(w, 'Space')).toBe('8px')
    expect(valueOf(w, 'Name')).toBe('accent')
    expect(w.text()).not.toContain('Unsaved changes')
    expect(w.text()).not.toContain('Not saved')
    expect(w.find('[data-test="error"]').exists()).toBe(false)
  })

  it('anEmptyOptionalValueShowsWhatIsDerived', async () => {
    const w = await open()
    const small = () => field(w, 'Small radius')

    expect(valueOf(w, 'Small radius')).toBe('')
    expect(box(w, 'Small radius').attributes('placeholder')).toBe('2px')
    expect(small().get('[data-test="hint"]').text()).toBe('derived')
    expect(box(w, 'Heading 1 size').attributes('placeholder')).toBe('39.0625px')

    await box(w, 'Radius').setValue('10px')
    expect(box(w, 'Small radius').attributes('placeholder')).toBe('5px')

    await box(w, 'Small radius').setValue('1px')
    expect(small().find('[data-test="hint"]').exists()).toBe(false)
    expect(property(w, '--aq-radius-small')).toBe('1px')

    await box(w, 'Small radius').setValue('')
    expect(small().get('[data-test="hint"]').text()).toBe('derived')
    expect(property(w, '--aq-radius-small')).toBe('5px')
    expect(w.findAll('[data-test="hint"]')).toHaveLength(8)
  })

  it('aShadowButtonFillsTheBox', async () => {
    const w = await open()

    await button(w, 'Strong').trigger('click')
    expect(valueOf(w, 'Shadow')).toBe('0 4px 12px rgb(0 0 0 / 0.2)')
    expect(property(w, '--aq-shadow')).toBe('0 4px 12px rgb(0 0 0 / 0.2)')
    await button(w, 'None').trigger('click')
    expect(valueOf(w, 'Shadow')).toBe('none')
    await button(w, 'Soft').trigger('click')
    expect(valueOf(w, 'Shadow')).toBe('0 1px 3px rgb(0 0 0 / 0.12)')
    expect(w.text()).not.toContain('Unsaved changes')
  })

  it('addsAndRemovesASitesColour', async () => {
    const w = await open(design({ colors: [{ name: 'accent', value: '#e07a1f' }] }))

    await button(w, 'Add a colour').trigger('click')
    const row = () => w.findAll('[data-test="colour"]')[1]
    await box(row(), 'Name').setValue('brand')
    await box(row(), 'Value').setValue('navy')
    expect(property(w, '--aq-color-brand')).toBe('navy')
    expect(w.text()).toContain('Unsaved changes')

    await w.get('[data-test="colour"] button[aria-label="Remove the colour accent"]').trigger('click')
    expect(w.findAll('[data-test="colour"]')).toHaveLength(1)
    expect(valueOf(w, 'Name')).toBe('brand')
    expect(property(w, '--aq-color-accent')).toBe('')

    await button(w, 'Add a colour').trigger('click')
    await box(row(), 'Name').setValue('second')
    await box(row(), 'Value').setValue('#222222')
    await save(w)
    expect(sent().colors).toEqual([{ name: 'brand', value: 'navy' }, { name: 'second', value: '#222222' }])
  })

  it('aColourErrorFromA422IsShownAtItsRow', async () => {
    const colors = [{ name: 'one', value: '#111111' }, { name: 'primary', value: 'nope(' }]
    const w = await open(design({ colors }), refusal(422, { 'colors[1].name': 'is built in', 'colors[1].value': 'must be a colour' }))
    await box(w, 'Space').setValue('10px')

    await save(w)

    const [first, second] = w.findAll('[data-test="colour"]')
    expect(field(second, 'Name').get('[data-test="error"]').text()).toBe('is built in')
    expect(field(second, 'Value').get('[data-test="error"]').text()).toBe('must be a colour')
    expect(first.find('[data-test="error"]').exists()).toBe(false)

    // The rows move up, so a message by position would now be at the wrong one.
    await first.get('button[aria-label="Remove the colour one"]').trigger('click')
    expect(w.find('[data-test="colour"] [data-test="error"]').exists()).toBe(false)
  })

  it('anUnplacedFontFileCanBePlaced', async () => {
    const w = await open(design({ fonts: folderFonts() }), refusal(422, { 'faces[Odd/Odd.woff2]': 'has the same weight and style as x' }))
    const odd = () => w.get('[data-file="Odd/Odd.woff2"]')
    expect(odd().text()).toContain('Choose a weight and style for this file')

    await box(odd(), 'Weight').setValue('400')
    expect(w.text()).toContain('Unsaved changes')
    await box(odd(), 'Style').setValue('italic')
    await save(w)

    expect(sent().faces).toEqual({
      'Inter/Inter-Bold.woff2': { weight: '700', style: 'normal' },
      'Odd/Odd.woff2': { weight: '400', style: 'italic' },
    })
    expect(field(odd(), 'Weight').get('[data-test="error"]').text()).toBe('has the same weight and style as x')
    expect(w.text()).not.toContain('faces[Odd/Odd.woff2]')
  })

  it('aHalfPlacedFontFileStopsTheSave', async () => {
    const message = 'Choose both a weight and a style, or neither.'
    const w = await open(design({ fonts: folderFonts() }))
    const odd = () => w.get('[data-file="Odd/Odd.woff2"]')
    const inter = () => w.get('[data-file="Inter/Inter.woff2"]')
    const messageAt = (file: Scope) => file.findAll('[data-test="error"]').map((e) => e.text())

    await box(odd(), 'Weight').setValue('400')
    await box(inter(), 'Style').setValue('italic')
    await save(w)

    expect(api.mock.calls.map(([method]) => method)).toEqual(['GET'])
    expect(messageAt(odd())).toEqual([message])
    expect(messageAt(inter())).toEqual([message])
    expect(messageAt(w.get('[data-file="Inter/Inter-Bold.woff2"]'))).toEqual([])
    expect(w.text()).toContain('Not saved')
    expect(valueOf(w, 'Space')).toBe('8px')

    await box(odd(), 'Style').setValue('normal')
    expect(messageAt(odd())).toEqual([])
    expect(messageAt(inter())).toEqual([message])
    await box(inter(), 'Weight').setValue('300')
    expect(w.text()).not.toContain('Not saved')
    await save(w)

    expect(sent().faces).toMatchObject({
      'Odd/Odd.woff2': { weight: '400', style: 'normal' },
      'Inter/Inter.woff2': { weight: '300', style: 'italic' },
    })
  })

  it('aFailedCompileCanBeTriedAgain', async () => {
    const w = await open()
    const saved = () => design({ values: { ...defaultValues(), space: '10px' }, fingerprint: 'first save' })
    await box(w, 'Space').setValue('10px')
    api.mockResolvedValueOnce({ compiled: false, output: 'first failure', fingerprint: 'first save' }).mockResolvedValueOnce(saved())
    await save(w)

    expect(w.text()).toContain('Saved, but the styles did not compile')
    expect(w.text()).not.toContain('Unsaved changes')
    expect(button(w, 'Save').attributes('disabled')).toBeUndefined()

    // Neither an edit nor taking it back removes the message.
    await box(w, 'Space').setValue('12px')
    await button(w, 'Reset').trigger('click')
    expect(w.get('[data-test="output"]').text()).toBe('first failure')
    expect(button(w, 'Save').attributes('disabled')).toBeUndefined()

    api.mockResolvedValueOnce({ compiled: true, output: '' }).mockResolvedValueOnce(saved())
    await save(w)

    const puts = api.mock.calls.filter(([method]) => method === 'PUT')
    expect(puts).toHaveLength(2)
    expect(puts[1][2]).toEqual({ ...puts[0][2], fingerprint: 'first save' })
    expect(w.text()).toContain('Saved and compiled')
    expect(w.text()).not.toContain('did not compile')
    expect(button(w, 'Save').attributes('disabled')).toBeDefined()
  })

  it('aCorrectedFieldLosesItsMessage', async () => {
    const colors = [{ name: 'one', value: '#111111' }, { name: 'two', value: '#222222' }]
    const w = await open(
      design({ colors, fonts: folderFonts() }),
      refusal(422, {
        space: 'space is wrong', radius: 'radius is wrong',
        'colors[0].name': 'first name is wrong', 'colors[0].value': 'first value is wrong',
        'colors[1].value': 'second value is wrong',
        'faces[Odd/Odd.woff2]': 'odd is wrong', 'faces[Inter/Inter-Bold.woff2]': 'bold is wrong',
        colour: 'belongs to no field',
      }),
    )
    const odd = () => w.get('[data-file="Odd/Odd.woff2"]')
    await box(odd(), 'Weight').setValue('400')
    await box(odd(), 'Style').setValue('normal')
    await save(w)
    const messages = () => w.findAll('[data-test="error"]').map((e) => e.text()).sort()
    const all = messages()
    expect(all).toHaveLength(7)
    const without = (...gone: string[]) => all.filter((message) => !gone.includes(message))

    await box(w, 'Space').setValue('10px')
    expect(messages()).toEqual(without('space is wrong'))

    const first = () => w.findAll('[data-test="colour"]')[0]
    await box(first(), 'Value').setValue('#333333')
    expect(messages()).toEqual(without('space is wrong', 'first value is wrong'))
    await box(first(), 'Name').setValue('uno')
    expect(messages()).toEqual(without('space is wrong', 'first value is wrong', 'first name is wrong'))

    await box(odd(), 'Style').setValue('italic')
    expect(messages()).toEqual(['bold is wrong', 'radius is wrong', 'second value is wrong'])
    await box(w.get('[data-file="Inter/Inter-Bold.woff2"]'), 'Weight').setValue('800')
    expect(messages()).toEqual(['radius is wrong', 'second value is wrong'])

    expect(w.text()).toContain('colour: belongs to no field')
    expect(w.text()).toContain('Not saved')
  })

  it('aChangedFontsFolderCanBeSavedWithoutAnEdit', async () => {
    const line = 'The fonts folder and the values file do not hold the same fonts. Save to use the fonts as they are in the folder.'
    const w = await open(design({ fonts: folderFonts(), fontsChanged: true }))

    expect(w.text()).toContain(line)
    expect(w.text()).not.toContain('Unsaved changes')
    expect(button(w, 'Save').attributes('disabled')).toBeUndefined()
    expect(button(w, 'Reset').attributes('disabled')).toBeDefined()

    // The read after the save fails: the line must go all the same.
    api.mockResolvedValueOnce({ compiled: true, output: '' }).mockRejectedValueOnce(refusal(500))
    await save(w)

    expect(sent()).toEqual({
      fingerprint: 'as loaded', values: defaultValues(), colors: [], faces: { 'Inter/Inter-Bold.woff2': { weight: '700', style: 'normal' } },
    })
    expect(w.text()).not.toContain(line)
    expect(w.text()).toContain('Saved and compiled')
    expect(button(w, 'Save').attributes('disabled')).toBeDefined()
  })

  it('aFamilyPlacedByHandCanBeChosenAndSavedAtOnce', async () => {
    const w = await open(design({ fonts: folderFonts() }))
    const odd = () => w.get('[data-file="Odd/Odd.woff2"]')
    const offered = () => box(w, 'Text font').findAll('option').map((o) => o.text())

    await box(odd(), 'Weight').setValue('400')
    expect(offered()).not.toContain('Odd')
    await box(odd(), 'Style').setValue('normal')
    expect(offered()).toContain('Odd')
    await box(w, 'Text font').setValue('Odd')
    await save(w)

    expect(sent().values['font-text']).toBe('Odd')
    expect(sent().faces['Odd/Odd.woff2']).toEqual({ weight: '400', style: 'normal' })
    expect(api.mock.calls.filter(([method]) => method === 'PUT')).toHaveLength(1)
  })

  it('aFamilyWithoutAFaceIsNotInTheDropDown', async () => {
    const w = await open(design({ fonts: folderFonts(), fontProblems: ['Legacy is not read.'] }))

    const options = box(w, 'Text font').findAll('option').slice(1).map((o) => o.text())
    expect(options).toEqual(['System sans-serif', 'System serif', 'System monospace', 'Inter'])
    expect(w.find('[data-file="Odd/Odd.woff2"]').exists()).toBe(true)
    expect(w.text()).toContain('Legacy is not read.')
    expect(w.text()).toContain('Inter has a problem.')
  })
})
