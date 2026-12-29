package dev.aquilacms.design.editor;

import com.fasterxml.jackson.annotation.JsonProperty;

/** What a value is, and so how it may be written. */
public enum ValueKind {
    /** Hex digits after {@code #}, a CSS colour name or a CSS colour function of plain numbers. */
    @JsonProperty("colour")
    COLOUR,
    /** A number of 0 or more followed by {@code px} or {@code rem}. */
    @JsonProperty("length")
    LENGTH,
    /** A number without a unit. */
    @JsonProperty("number")
    NUMBER,
    /** The key of a font: a built-in stack or a font family. */
    @JsonProperty("font")
    FONT,
    /** A CSS box shadow of one to four layers, or {@code none}. */
    @JsonProperty("shadow")
    SHADOW
}
