import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import FontFiles from './FontFiles.vue'
import { components } from './testStubs'
import { folderFonts } from './testData'

it('lists unplaced files first, with the problems, and reports a choice', async () => {
  const faces = {
    'Inter/Inter.woff2': { weight: '', style: '' },
    'Inter/Inter-Bold.woff2': { weight: '700', style: 'normal' },
    'Odd/Odd.woff2': { weight: '', style: '' },
  }
  const w = mount(FontFiles, {
    props: { fonts: folderFonts(), faces, errors: {}, problems: ['Bad is not read.'] },
    global: { components },
  })

  expect(w.findAll('[data-file]').map((f) => f.attributes('data-file'))).toEqual(Object.keys(faces))
  expect(w.text()).toContain('Bad is not read.')
  expect(w.text()).toContain('Inter has a problem.')
  const unplaced = w.get('[data-file="Inter/Inter.woff2"]')
  expect(unplaced.text()).toContain('Choose a weight and style for this file')
  expect(w.get('[data-file="Inter/Inter-Bold.woff2"]').text()).not.toContain('Choose a weight and style for this file')
  const [weight, style] = unplaced.findAll('select')
  expect(weight.findAll('option').slice(1).map((o) => [o.attributes('value'), o.text()])).toEqual([
    ...[1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => [`${n}00`, `${n}00`]),
    ['100 900', 'variable'],
  ])
  expect(style.findAll('option').slice(1).map((o) => o.text())).toEqual(['normal', 'italic'])

  await weight.setValue('100 900')

  expect(w.emitted('change')).toEqual([['Inter/Inter.woff2', { weight: '100 900' }]])
})

it('says at a file that lost a clash what the matter is', () => {
  const [inter] = folderFonts().filter((font) => font.key === 'Inter')
  const faces = { 'Inter/Inter.woff2': { weight: '', style: '' }, 'Inter/Inter-Bold.woff2': { weight: '700', style: 'normal' } }
  const w = mount(FontFiles, {
    props: { fonts: [{ ...inter, clashed: ['Inter/Inter.woff2'] }], faces, errors: {}, problems: [] },
    global: { components },
  })
  const lost = w.get('[data-file="Inter/Inter.woff2"]')

  expect(lost.text()).toContain('Another file has this weight and style. Choose another, or remove one of the files.')
  expect(lost.text()).not.toContain('Choose a weight and style for this file')
})
