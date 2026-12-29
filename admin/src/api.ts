// The module's two endpoints, /cms/api/admin/design, through the admin app's own API function, and what they send.

export type Kind = 'color' | 'length' | 'number' | 'font' | 'shadow'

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

/**
 * One font; it can be chosen when it is built in or has a face. The screen also offers a family with a file that is being
 * given a weight and style in the form.
 */
export interface Font {
  key: string
  label: string
  builtIn: boolean
  faces: Face[]
  /** Files that are not placed: they say no weight and style, or one that another file has (see `clashed`). */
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
  /** Which content of the values file this is. A save sends it back, and is refused when the file has changed since. */
  fingerprint: string
  values: Record<string, string> | null
  colors: NamedColour[] | null
  definitions: Definition[]
  fonts: Font[]
  /** What is wrong with the folders that are not families, and font files outside a folder. */
  fontProblems: string[]
  /** Whether a save would write other fonts than the values file declares: the two do not hold the same. */
  fontsChanged: boolean
}

export type Placement = Pick<Face, 'weight' | 'style'>

export interface Change {
  fingerprint: string
  values: Record<string, string>
  colors: NamedColour[]
  faces: Record<string, Placement>
}

export interface SaveResult {
  compiled: boolean
  output: string
  /** Which content the values file has now, for the next save. */
  fingerprint: string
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
