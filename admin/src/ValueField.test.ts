import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import ValueField from './ValueField.vue'
import { components } from './testStubs'
import { definitions } from './testData'

const definition = (name: string) => definitions().find((d) => d.name === name)!
const field = (name: string, modelValue: string, more: Record<string, unknown> = {}) =>
  mount(ValueField, { props: { definition: definition(name), modelValue, ...more }, global: { components } })

it('shows a colour as text, a swatch and the picker, which writes hex', async () => {
  const w = field('color-primary', 'rgb(1 2 3)')
  expect(w.get('input:not([type])').element).toHaveProperty('value', 'rgb(1 2 3)')
  expect(w.get('[data-test="swatch"]').attributes('style')).toContain('background-color: rgb(1, 2, 3)')
  const picker = w.get('input[type="color"]')
  expect(picker.attributes('aria-label')).toBe('Pick Primary')

  await picker.setValue('#abcdef')

  expect(w.emitted('update:modelValue')).toEqual([['#abcdef']])
})

it.each([
  ['#abc', '#aabbcc'],
  ['#AbCdEf80', '#abcdef'],
  ['navy', '#000000'],
])('gives the picker %s as %s', (value, picked) => {
  expect(field('color-primary', value).get('input[type="color"]').element).toHaveProperty('value', picked)
})

it('ties the label to the text box and shows the error', () => {
  const w = field('space', '8x', { error: 'must be a length' })
  expect(w.get('label').attributes('for')).toBe(w.get('input').attributes('id'))
  expect(w.get('[data-test="error"]').text()).toBe('must be a length')
})

it('says a value is derived only while it is not set', async () => {
  const w = field('radius-small', '', { placeholder: '2px' })
  expect(w.get('input').attributes('placeholder')).toBe('2px')
  expect(w.get('[data-test="hint"]').text()).toBe('derived')
  await w.setProps({ modelValue: '3px' })
  expect(w.find('[data-test="hint"]').exists()).toBe(false)
})

it('fills the shadow box from its three buttons', async () => {
  const w = field('shadow', 'none')
  for (const button of w.findAll('button')) await button.trigger('click')
  expect(w.findAll('button').map((b) => b.text())).toEqual(['None', 'Soft', 'Strong'])
  expect(w.emitted('update:modelValue')).toEqual([
    ['none'], ['0 1px 3px rgb(0 0 0 / 0.12)'], ['0 4px 12px rgb(0 0 0 / 0.2)'],
  ])
})
