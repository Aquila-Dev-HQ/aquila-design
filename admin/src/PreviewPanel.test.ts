import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import PreviewPanel from './PreviewPanel.vue'
import { defaultValues, folderFonts } from './testData'

const styles = () => [...document.head.querySelectorAll('style[data-aq-preview]')].map((s) => s.textContent)

it('sets the properties on its own root only and shows the samples', () => {
  const values = { ...defaultValues(), 'color-accent': '#e07a1f', 'color-accent-dark': '#000000' }
  const w = mount(PreviewPanel, { props: { values, fonts: folderFonts() }, attachTo: document.body })
  const root = w.element as HTMLElement

  expect(root.style.getPropertyValue('--aq-color-primary')).toBe('#2f5d8a')
  expect(document.documentElement.getAttribute('style')).toBeNull()
  expect(document.body.getAttribute('style')).toBeNull()
  for (const selector of ['h1', 'h2', 'h3', 'p a', 'p code', 'pre code']) expect(w.find(selector).exists(), selector).toBe(true)
  expect(w.findAll('button').map((b) => b.text())).toEqual(['Button', 'Secondary'])
  expect(w.findAll('[data-colour]').map((s) => s.attributes('data-colour'))).toEqual([
    'primary', 'secondary', 'text', 'background', 'border', 'success', 'warning', 'error', 'accent',
  ])
  expect((w.get('[data-colour="accent"]').element as HTMLElement).getAttribute('style')).toContain('var(--aq-on-accent)')
  w.unmount()
})

it('loads the folder fonts while it is shown and removes them when it is left', async () => {
  const w = mount(PreviewPanel, { props: { values: defaultValues(), fonts: folderFonts() } })
  expect(styles()).toHaveLength(1)
  expect(styles()[0]).toContain('url("/fonts/Inter/Inter-Bold.woff2")')

  await w.setProps({ fonts: [] })
  expect(styles()).toEqual([''])

  w.unmount()
  expect(styles()).toEqual([])
})
