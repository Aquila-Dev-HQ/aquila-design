package dev.aquilacms.design.editor;

/**
 * One value a site can set.
 *
 * @param name         the Sass variable's name, without the {@code $}
 * @param group        the group it is shown in
 * @param label        what it is called on the screen
 * @param kind         how it may be written
 * @param defaultValue the value the Sass gives it, without quotes; empty when it gives none
 * @param optional     whether a site may leave it unset, so that it follows from other values
 */
public record ValueDefinition(String name, String group, String label, ValueKind kind, String defaultValue,
        boolean optional) {
}
