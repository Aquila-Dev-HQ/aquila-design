package dev.aquilacms.design.editor;

/** What a value is, and so how it may be written. */
public enum ValueKind {
    /** {@code #} and 3 or 6 hex digits. */
    COLOUR,
    /** A number of 0 or more followed by {@code px} or {@code rem}. */
    LENGTH,
    /** A number without a unit. */
    NUMBER,
    /** The key of a font: a built-in stack or a font family. */
    FONT,
    /** One of the definition's choices. */
    CHOICE
}
