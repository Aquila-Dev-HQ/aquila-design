package dev.aquilacms.design.editor;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
            optionalLength("radius-small", "radius", "Small radius"),
            optionalLength("radius-large", "radius", "Large radius"),
            font("font-text", "Text font", "system-sans"),
            font("font-heading", "Heading font", "system-sans"),
            font("font-code", "Code font", "system-mono"),
            length("font-size", "typography", "Font size", "16px"),
            new ValueDefinition("heading-scale", "typography", "Heading scale", ValueKind.NUMBER, "1.25", false),
            optionalLength("font-size-h1", "typography", "Heading 1 size"),
            optionalLength("font-size-h2", "typography", "Heading 2 size"),
            optionalLength("font-size-h3", "typography", "Heading 3 size"),
            optionalLength("font-size-h4", "typography", "Heading 4 size"),
            optionalLength("font-size-h5", "typography", "Heading 5 size"),
            optionalLength("font-size-h6", "typography", "Heading 6 size"),
            length("content-width", "layout", "Content width", "72rem"),
            length("breakpoint-small", "layout", "Small breakpoint", "36rem"),
            length("breakpoint-medium", "layout", "Medium breakpoint", "48rem"),
            length("breakpoint-large", "layout", "Large breakpoint", "64rem"),
            length("breakpoint-xlarge", "layout", "Extra large breakpoint", "80rem"),
            new ValueDefinition("shadow", "shadows", "Shadow", ValueKind.SHADOW, "0 1px 3px rgb(0 0 0 / 0.12)",
                    false));

    private static final List<String> BREAKPOINTS =
            List.of("breakpoint-small", "breakpoint-medium", "breakpoint-large", "breakpoint-xlarge");

    private static final Set<String> BUILT_IN_COLOURS = DEFINITIONS.stream()
            .filter(definition -> definition.kind() == ValueKind.COLOUR)
            .map(definition -> definition.name().substring("color-".length()))
            .collect(Collectors.toUnmodifiableSet());

    // Far longer than four box shadows with every number written out. A longer text is refused unread: the time that
    // some of the patterns take grows with the square of its length. The admin screen's preview has the same limit.
    private static final int MAX_LENGTH = 500;
    private static final String TOO_LONG = "is too long: at most " + MAX_LENGTH + " characters";

    // Each is matched against the whole value. Nothing they, or ColourForm, accept can end the statement a value is
    // written into.
    private static final Pattern LENGTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(px|rem)");
    private static final Pattern NUMBER = Pattern.compile("[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+");
    // A font is written inside single quotes: no quote, backslash, line break or # (which starts interpolation).
    static final Pattern FONT = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} _.-]*");

    private static final Pattern COLOUR_NAME = Pattern.compile("[a-z][a-z0-9-]{0,39}");
    // A shadow is written inside single quotes; its layers hold only what SHADOW_LENGTH, "inset" and ColourForm accept.
    private static final Pattern SHADOW_LENGTH =
            Pattern.compile("0|[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:px|rem|em)");

    private static final Pattern SHADOW_LAYERS = Pattern.compile(" *,(?![^()]*\\)) *");
    private static final Pattern SHADOW_PARTS = Pattern.compile(" +(?![^()]*\\))");
    private static final Pattern SHADOW_ORDER = Pattern.compile("[ic]*l{2,4}[ic]*");
    private static final String COLOUR_PROBLEM =
            "must be a colour: # and hex digits, a CSS colour name, or a function such as rgb() or oklch()";

    private DesignValues() {
    }

    /** Every value's default, by name, in definition order. The map can be changed. */
    public static Map<String, String> defaults() {
        Map<String, String> defaults = new LinkedHashMap<>();
        DEFINITIONS.forEach(definition -> defaults.put(definition.name(), definition.defaultValue()));
        return defaults;
    }

    /**
     * Checks a set of values.
     *
     * @param values   the values, by name; every one must be there, except that an optional one may be absent or empty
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
     * Checks the colours a site adds to the built-in ones.
     *
     * @return what is wrong, by {@code colors[<index>].name} and {@code colors[<index>].value}; empty when they are valid
     */
    public static Map<String, String> validateColours(List<NamedColour> colours) {
        Map<String, String> problems = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < colours.size(); i++) {
            NamedColour colour = colours.get(i);
            String nameProblem = nameProblem(colour.name());
            if (nameProblem == null && !names.add(colour.name())) {
                nameProblem = "is the name of another colour";
            }
            if (nameProblem != null) {
                problems.put("colors[" + i + "].name", nameProblem);
            }
            String valueProblem = colour.value() == null ? COLOUR_PROBLEM : colourProblem(colour.value());
            if (valueProblem != null) {
                problems.put("colors[" + i + "].value", valueProblem);
            }
        }
        return problems;
    }

    private static String colourProblem(String value) {
        if (value.length() > MAX_LENGTH) {
            return TOO_LONG;
        }
        return ColourForm.matches(value) ? null : COLOUR_PROBLEM;
    }

    private static String nameProblem(String name) {
        if (name != null && name.length() > MAX_LENGTH) {
            return TOO_LONG;
        }
        if (name == null || !COLOUR_NAME.matcher(name).matches()) {
            return "must be a lower-case letter followed by at most 39 lower-case letters, digits or hyphens";
        }
        if (name.endsWith("-light") || name.endsWith("-dark")) {
            return "must not end in -light or -dark, which name a colour's shades";
        }
        return BUILT_IN_COLOURS.contains(name) ? "is the name of a built-in colour" : null;
    }

    /**
     * What is wrong with the names and with how each value is written, leaving aside ranges, which fonts exist and how
     * values relate to each other.
     */
    static Map<String, String> formProblems(Map<String, String> values) {
        Map<String, String> problems = new LinkedHashMap<>();
        for (ValueDefinition definition : DEFINITIONS) {
            String value = values.get(definition.name());
            if (definition.optional() && (value == null || value.isEmpty())) {
                continue;
            }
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
        if (value.length() > MAX_LENGTH) {
            return TOO_LONG;
        }
        return switch (definition.kind()) {
            case COLOUR -> colourProblem(value);
            case LENGTH -> LENGTH.matcher(value).matches() ? null : "must be a number followed by px or rem";
            case NUMBER -> NUMBER.matcher(value).matches() ? null : "must be a number without a unit";
            case FONT -> FONT.matcher(value).matches() ? null : "must be the name of a font";
            case SHADOW -> isShadow(value) ? null
                    : "must be none, or up to four box shadows separated by commas";
        };
    }

    /** Whether the text is {@code none} or one to four box shadows. */
    private static boolean isShadow(String text) {
        if (text.equals("none")) {
            return true;
        }
        // The commas and spaces inside a colour function's brackets separate nothing here.
        // The limit of -1 keeps an empty layer after a last comma, so that it is refused.
        String[] layers = SHADOW_LAYERS.split(text, -1);
        return layers.length <= 4 && Arrays.stream(layers).allMatch(DesignValues::isShadowLayer);
    }

    /** Two to four lengths next to each other, with at most one {@code inset} and one colour before or after them. */
    private static boolean isShadowLayer(String layer) {
        StringBuilder kinds = new StringBuilder();
        for (String part : SHADOW_PARTS.split(layer, -1)) {
            if (part.equals("inset")) {
                kinds.append('i');
            } else if (SHADOW_LENGTH.matcher(part).matches()) {
                kinds.append('l');
            } else if (ColourForm.matches(part)) {
                kinds.append('c');
            } else {
                return false;
            }
        }
        return SHADOW_ORDER.matcher(kinds).matches()
                && kinds.indexOf("i") == kinds.lastIndexOf("i") && kinds.indexOf("c") == kinds.lastIndexOf("c");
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
        return new ValueDefinition(name, "colours", label, ValueKind.COLOUR, defaultValue, false);
    }

    private static ValueDefinition length(String name, String group, String label, String defaultValue) {
        return new ValueDefinition(name, group, label, ValueKind.LENGTH, defaultValue, false);
    }

    private static ValueDefinition optionalLength(String name, String group, String label) {
        return new ValueDefinition(name, group, label, ValueKind.LENGTH, "", true);
    }

    private static ValueDefinition font(String name, String label, String defaultValue) {
        return new ValueDefinition(name, "typography", label, ValueKind.FONT, defaultValue, false);
    }
}
