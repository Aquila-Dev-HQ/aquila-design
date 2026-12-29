// The module's two endpoints, /cms/api/admin/design, through the admin app's own API function, and what they send.

export type Kind = 'colour' | 'length' | 'number' | 'font' | 'shadow'

export interface Definition {
  name: string
  group: string
  label: string
  kind: Kind
  defaultValue: string
  /** Whether it may be left empty, so that it follows from other values. */
  optional: boolean
}

export interface Face {
  weight: string
  style: string
  file: string
}

/** One font; it can be chosen when it is built in or has a face. */
export interface Font {
  key: string
  label: string
  builtIn: boolean
  faces: Face[]
  /** Files that have no weight and style yet. */
  unplaced: string[]
  problems: string[]
  /** Those of the unplaced files that do say a weight and style, which another file has. */
  clashed: string[]
}

export interface NamedColour {
  name: string
  value: string
}

export interface Design {
  readable: boolean
  problems: string[]
  /** The file's text when it cannot be read as values, otherwise null. */
  content: string | null
  file: string
  values: Record<string, string> | null
  colors: NamedColour[] | null
  definitions: Definition[]
  fonts: Font[]
  fontProblems: string[]
  /** Whether the fonts folder has changed, so that a save would write other fonts than the file declares. */
  fontsChanged: boolean
}

export type Placement = Pick<Face, 'weight' | 'style'>

export interface Change {
  values: Record<string, string>
  colors: NamedColour[]
  faces: Record<string, Placement>
}

export interface SaveResult {
  compiled: boolean
  output: string
}

export const loadDesign = () => window.AquilaAdmin.api<Design>('GET', '/design')

export const saveDesign = (change: Change) => window.AquilaAdmin.api<SaveResult>('PUT', '/design', change)

/** What the admin app's ApiError tells; the status is 0 when no answer came. */
export function failureOf(error: unknown): { status: number; errors: Record<string, string>; message: string } {
  const failure = (error ?? {}) as { status?: number; errors?: Record<string, string>; detail?: string; message?: string }
  return {
    status: failure.status ?? 0,
    errors: failure.errors ?? {},
    message: failure.detail || failure.message || 'The request failed.',
  }
}
