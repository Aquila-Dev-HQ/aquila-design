package dev.aquilacms.design.editor;

import java.util.List;

/**
 * One value a site can set.
 *
 * @param name         the Sass variable's name, without the {@code $}
 * @param group        the group it is shown in
 * @param label        what it is called on the screen
 * @param kind         how it may be written
 * @param defaultValue the value the Sass gives it, without quotes
 * @param choices      the allowed values of a {@link ValueKind#CHOICE}, otherwise empty
 */
public record ValueDefinition(String name, String group, String label, ValueKind kind, String defaultValue,
        List<String> choices) {
}
