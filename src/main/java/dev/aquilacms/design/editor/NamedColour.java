package dev.aquilacms.design.editor;

/**
 * A colour a site adds to the built-in ones.
 *
 * @param name  what it is called in {@code $colors}
 * @param value the colour, as written in Sass
 */
public record NamedColour(String name, String value) {
}
