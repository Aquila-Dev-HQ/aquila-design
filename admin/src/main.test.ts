import { expect, it, vi } from 'vitest'
import DesignScreen from './DesignScreen.vue'

it('registersOneScreenAtDesign', async () => {
  const registerScreen = vi.fn()
  const registerFieldEditor = vi.fn()
  window.AquilaAdmin = { version: 2, registerScreen, registerFieldEditor } as unknown as typeof window.AquilaAdmin
  await import('./main')

  expect(registerScreen).toHaveBeenCalledTimes(1)
  const [screen] = registerScreen.mock.calls[0]
  expect(screen).toMatchObject({ path: 'design', label: 'Design', icon: 'i-lucide-palette' })
  expect(screen.component.__name).toBe(DesignScreen.__name)
  expect(registerFieldEditor).not.toHaveBeenCalled()
})
