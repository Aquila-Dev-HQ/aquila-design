package dev.aquilacms.design.editor;

/** What a value is, and so how it may be written. */
public enum ValueKind {
    /** Hex digits after {@code #}, a CSS colour name or a CSS colour function of plain numbers. */
    COLOUR,
    /** A number of 0 or more followed by {@code px} or {@code rem}. */
    LENGTH,
    /** A number without a unit. */
    NUMBER,
    /** The key of a font: a built-in stack or a font family. */
    FONT,
    /** A CSS box shadow of one to four layers, or {@code none}. */
    SHADOW
}
