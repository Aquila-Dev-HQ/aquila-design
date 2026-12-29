import { expect, it, vi } from 'vitest'
import { failureOf, loadDesign, saveDesign } from './api'

it('asks the admin app for the design and sends it back', async () => {
  const api = vi.fn().mockResolvedValue('answer')
  window.AquilaAdmin = { api } as unknown as typeof window.AquilaAdmin
  const change = { fingerprint: 'abc', values: { space: '8px' }, colors: [], faces: {} }

  expect(await loadDesign()).toBe('answer')
  expect(await saveDesign(change)).toBe('answer')

  expect(api.mock.calls).toEqual([['GET', '/design'], ['PUT', '/design', change]])
})

it('reads the status, the field errors and the message of a failure', () => {
  const refused = Object.assign(new Error('Unprocessable'), { status: 422, detail: 'Unprocessable', errors: { space: 'no' } })
  expect(failureOf(refused)).toEqual({ status: 422, errors: { space: 'no' }, message: 'Unprocessable' })
  expect(failureOf(new TypeError('Failed to fetch'))).toEqual({ status: 0, errors: {}, message: 'Failed to fetch' })
  expect(failureOf(undefined)).toEqual({ status: 0, errors: {}, message: 'The request failed.' })
})
