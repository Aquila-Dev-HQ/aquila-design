package dev.aquilacms.design.editor;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The values a site can set, their defaults and what makes a set of them valid. */
public final class DesignValues {

    /** In the order they are written to the values file. */
    public static final List<ValueDefinition> DEFINITIONS = List.of(
            colour("color-primary", "Primary", "#2f5d8a"),
            colour("color-secondary", "Secondary", "#6b4f9e"),
            colour("color-text", "Text", "#1c1f23"),
            colour("color-background", "Background", "#ffffff"),
            colour("color-border", "Border", "#d5d9de"),
            colour("color-success", "Success", "#2e7d32"),
            colour("color-warning", "Warning", "#b26a00"),
            colour("color-error", "Error", "#b3261e"),
            length("space", "spacing", "Space", "8px"),
            length("radius", "radius", "Radius", "4px"),
            font("font-text", "Text font", "system-sans"),
            font("font-heading", "Heading font", "system-sans"),
            font("font-code", "Code font", "system-mono"),
            length("font-size", "typography", "Font size", "16px"),
            new ValueDefinition("heading-scale", "typography", "Heading scale", ValueKind.NUMBER, "1.25", List.of()),
            length("content-width", "layout", "Content width", "72rem"),
            length("breakpoint-small", "layout", "Small breakpoint", "36rem"),
            length("breakpoint-medium", "layout", "Medium breakpoint", "48rem"),
            length("breakpoint-large", "layout", "Large breakpoint", "64rem"),
            length("breakpoint-xlarge", "layout", "Extra large breakpoint", "80rem"),
            new ValueDefinition("shadow", "shadows", "Shadow", ValueKind.CHOICE, "soft",
                    List.of("none", "soft", "strong")));

    private static final List<String> BREAKPOINTS =
            List.of("breakpoint-small", "breakpoint-medium", "breakpoint-large", "breakpoint-xlarge");

    // Each is matched against the whole value. Nothing they accept can end the statement a value is written into.
    private static final Pattern COLOUR = Pattern.compile("#(?:[0-9a-fA-F]{3}){1,2}");
    private static final Pattern LENGTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(px|rem)");
    private static final Pattern NUMBER = Pattern.compile("[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+");
    // A font is written inside single quotes: no quote, backslash, line break or # (which starts interpolation).
    private static final Pattern FONT = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} _.-]*");

    private DesignValues() {
    }

    /** Every value's default, by name, in definition order. The map can be changed. */
    public static Map<String, String> defaults() {
        Map<String, String> defaults = new LinkedHashMap<>();
        DEFINITIONS.forEach(definition -> defaults.put(definition.name(), definition.defaultValue()));
        return defaults;
    }

    /**
     * Checks a complete set of values.
     *
     * @param values   all the values, by name
     * @param fontKeys the fonts that may be chosen
     * @return what is wrong, by name; empty when the values are valid
     */
    public static Map<String, String> validate(Map<String, String> values, Set<String> fontKeys) {
        Map<String, String> problems = formProblems(values);
        for (ValueDefinition definition : DEFINITIONS) {
            String name = definition.name();
            if (problems.containsKey(name)) {
                continue;
            }
            if (definition.kind() == ValueKind.FONT && !fontKeys.contains(values.get(name))) {
                problems.put(name, "is not one of the fonts on offer");
            } else if (definition.kind() == ValueKind.NUMBER && !between1And2(values.get(name))) {
                problems.put(name, "must be between 1 and 2");
            }
        }
        if (BREAKPOINTS.stream().noneMatch(problems::containsKey)) {
            checkBreakpoints(values, problems);
        }
        return problems;
    }

    /**
     * What is wrong with the names and with how each value is written, leaving aside ranges, which fonts exist and how
     * values relate to each other.
     */
    static Map<String, String> formProblems(Map<String, String> values) {
        Map<String, String> problems = new LinkedHashMap<>();
        for (ValueDefinition definition : DEFINITIONS) {
            String value = values.get(definition.name());
            String problem = value == null ? "is missing" : formProblem(definition, value);
            if (problem != null) {
                problems.put(definition.name(), problem);
            }
        }
        Map<String, String> known = defaults();
        values.keySet().stream().filter(name -> !known.containsKey(name))
                .forEach(name -> problems.put(name, "is not a value of the design system"));
        return problems;
    }

    /** What is wrong with how the value is written, or null. */
    static String formProblem(ValueDefinition definition, String value) {
        return switch (definition.kind()) {
            case COLOUR -> COLOUR.matcher(value).matches() ? null : "must be # and 3 or 6 hex digits";
            case LENGTH -> LENGTH.matcher(value).matches() ? null : "must be a number followed by px or rem";
            case NUMBER -> NUMBER.matcher(value).matches() ? null : "must be a number without a unit";
            case FONT -> FONT.matcher(value).matches() ? null : "must be the name of a font";
            case CHOICE -> definition.choices().contains(value) ? null
                    : "must be one of " + String.join(", ", definition.choices());
        };
    }

    private static boolean between1And2(String number) {
        BigDecimal value = new BigDecimal(number);
        return value.compareTo(BigDecimal.ONE) >= 0 && value.compareTo(BigDecimal.TWO) <= 0;
    }

    /** The breakpoints share the smallest one's unit, and each is wider than the one before it. */
    private static void checkBreakpoints(Map<String, String> values, Map<String, String> problems) {
        String unit = unit(values.get(BREAKPOINTS.getFirst()));
        for (int i = 1; i < BREAKPOINTS.size(); i++) {
            String name = BREAKPOINTS.get(i);
            String previous = values.get(BREAKPOINTS.get(i - 1));
            String current = values.get(name);
            if (!unit(current).equals(unit)) {
                problems.put(name, "must use the same unit as the other breakpoints");
            } else if (unit(previous).equals(unit) && number(current).compareTo(number(previous)) <= 0) {
                problems.put(name, "must be wider than the breakpoint before it");
            }
        }
    }

    /** The unit of a well-formed length. */
    private static String unit(String length) {
        return length.endsWith("rem") ? "rem" : "px";
    }

    private static BigDecimal number(String length) {
        return new BigDecimal(length.substring(0, length.length() - unit(length).length()));
    }

    private static ValueDefinition colour(String name, String label, String defaultValue) {
        return new ValueDefinition(name, "colours", label, ValueKind.COLOUR, defaultValue, List.of());
    }

    private static ValueDefinition length(String name, String group, String label, String defaultValue) {
        return new ValueDefinition(name, group, label, ValueKind.LENGTH, defaultValue, List.of());
    }

    private static ValueDefinition font(String name, String label, String defaultValue) {
        return new ValueDefinition(name, "typography", label, ValueKind.FONT, defaultValue, List.of());
    }
}
