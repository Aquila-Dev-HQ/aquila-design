// The module's two endpoints, /cms/api/admin/design, through the admin app's own API function, and what they send.

/** What sort of value a definition takes, which decides the control it gets and how it is checked. */
export type Kind = 'color' | 'length' | 'number' | 'font' | 'shadow'

/** One value a site can set, as the server describes it. */
export interface Definition {
  /** Such as `color-primary`; the form's values and a refused save's messages go by it. */
  name: string
  /** The section of the screen it is shown in, such as `colors` or `typography`. */
  group: string
  label: string
  kind: Kind
  defaultValue: string
  /** Whether it may be left empty, so that it follows from other values. */
  optional: boolean
}

/** One font file of a family, with the weight and style it is declared for. */
export interface Face {
  /** `100` to `900`, or `100 900` for a variable font. */
  weight: string
  /** `normal` or `italic`. */
  style: string
  /** The path from the fonts folder, such as `Inter/Inter-Bold.woff2`. */
  file: string
}

/**
 * One font; it can be chosen when it is built in or has a face. The screen also offers a family with a file that is being
 * given a weight and style in the form.
 */
export interface Font {
  /** What a value of the kind font holds to choose it: `system-sans`, or the name of a family of the fonts folder. */
  key: string
  label: string
  /** Whether it is one of the system fonts, which have no files; otherwise a family of the fonts folder. */
  builtIn: boolean
  /** The placed files: each has a weight and style that no other file of the family has. */
  faces: Face[]
  /** Files that are not placed: they say no weight and style, or one that another file has (see `clashed`). */
  unplaced: string[]
  /** What is wrong with the family, as sentences to show. */
  problems: string[]
  /** Those of the unplaced files that do say a weight and style, which another file has. */
  clashed: string[]
}

/** A colour of the site's own, beside the built-in ones. */
export interface NamedColor {
  name: string
  value: string
}

/** What the server answers to a read: the values file as it is now, and what the screen needs to edit it. */
export interface Design {
  /** Whether the values file can be read as values. When not, `problems` and `content` say why; there is no form. */
  readable: boolean
  /** Why the file cannot be read; empty when it can. */
  problems: string[]
  /** The file's text when it cannot be read as values, otherwise null. */
  content: string | null
  /** The values file's path in the site's folder, to show. */
  file: string
  /** Which content of the values file this is. A save sends it back, and is refused when the file has changed since. */
  fingerprint: string
  /** The values by name; null when the file cannot be read. */
  values: Record<string, string> | null
  /** The site's own colours; null when the file cannot be read. */
  colors: NamedColor[] | null
  definitions: Definition[]
  /** The built-in fonts, then the families of the fonts folder. */
  fonts: Font[]
  /** What is wrong with the folders that are not families, and font files outside a folder. */
  fontProblems: string[]
  /** Whether a save would write other fonts than the values file declares: the two do not hold the same. */
  fontsChanged: boolean
}

/** The weight and style a file is given; both empty in the form while it has none. */
export type Placement = Pick<Face, 'weight' | 'style'>

/** What a save sends: every value and colour of the form, and the files that are given a weight and style. */
export interface Change {
  /** The fingerprint of the design that was read; the server answers 409 when the file has another one now. */
  fingerprint: string
  values: Record<string, string>
  colors: NamedColor[]
  /** By file, as in `Face.file`. */
  faces: Record<string, Placement>
}

/** The answer to a save that wrote the values file. */
export interface SaveResult {
  /** Whether the site's styles compiled with the new values. The file is written either way. */
  compiled: boolean
  /** What the Sass compiler printed, to show when it failed. */
  output: string
  /** Which content the values file has now, for the next save. */
  fingerprint: string
}

/** Reads the design values and the fonts as they are on disk now. */
export const loadDesign = () => window.AquilaAdmin.api<Design>('GET', '/design')

/**
 * Writes the values file and compiles the styles. Rejects with the admin app's ApiError: status 422 with messages by
 * field when something sent is not valid, 409 when the file is not the one that was read.
 */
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
