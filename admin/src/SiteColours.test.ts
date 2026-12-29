import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import SiteColours from './SiteColours.vue'
import { components } from './testStubs'

const rows = [{ id: 1, name: 'accent', value: '#e07a1f' }]

it('changes, removes and adds rows, without changing what it was given', async () => {
  const w = mount(SiteColours, { props: { colours: rows, errors: {} }, global: { components } })
  const [name, value] = w.findAll('input:not([type])')

  await name.setValue('brand')
  await value.setValue('navy')
  await w.findAll('button').find((b) => b.text() === 'Remove')!.trigger('click')
  await w.findAll('button').find((b) => b.text() === 'Add a colour')!.trigger('click')

  expect(w.emitted('change')).toEqual([[0, { name: 'brand' }], [0, { value: 'navy' }]])
  expect(w.emitted('remove')).toEqual([[0]])
  expect(w.emitted('add')).toHaveLength(1)
  expect(rows).toEqual([{ id: 1, name: 'accent', value: '#e07a1f' }])
})
