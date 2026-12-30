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
            color("color-primary", "Primary", "#2f5d8a"),
            color("color-secondary", "Secondary", "#6b4f9e"),
            color("color-text", "Text", "#1c1f23"),
            color("color-background", "Background", "#ffffff"),
            color("color-border", "Border", "#d5d9de"),
            color("color-success", "Success", "#2e7d32"),
            color("color-warning", "Warning", "#b26a00"),
            color("color-error", "Error", "#b3261e"),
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

    // From the narrowest to the widest: the order they are compared in.
    private static final List<String> BREAKPOINTS =
            List.of("breakpoint-small", "breakpoint-medium", "breakpoint-large", "breakpoint-xlarge");

    // The built-in colours as $colors names them, without "color-": a site's own colour cannot take one of these names.
    private static final Set<String> BUILT_IN_COLORS = DEFINITIONS.stream()
            .filter(definition -> definition.kind() == ValueKind.COLOR)
            .map(definition -> definition.name().substring("color-".length()))
            .collect(Collectors.toUnmodifiableSet());

    // Far longer than four box shadows with every number written out. A longer text is refused unread: the time that
    // some of the patterns take grows with the square of its length. The admin screen's preview has the same limit.
    private static final int MAX_LENGTH = 500;
    private static final String TOO_LONG = "is too long: at most " + MAX_LENGTH + " characters";

    // Each is matched against the whole value. Nothing they, or ColorForm, accept can end the statement a value is
    // written into.
    private static final Pattern LENGTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(px|rem)");
    private static final Pattern NUMBER = Pattern.compile("[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+");
    // A font is written inside single quotes: no quote, backslash, line break or # (which starts interpolation).
    static final Pattern FONT = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} _.-]*");

    // The name of one of a site's own colours.
    private static final Pattern COLOR_NAME = Pattern.compile("[a-z][a-z0-9-]{0,39}");
    // A shadow is written inside single quotes; its layers hold only what SHADOW_LENGTH, "inset" and ColorForm accept.
    private static final Pattern SHADOW_LENGTH =
            Pattern.compile("0|[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:px|rem|em)");

    // The commas between layers and the spaces between the parts of a layer. The lookahead leaves out those inside
    // brackets: after them, a ")" comes before any "(".
    private static final Pattern SHADOW_LAYERS = Pattern.compile(" *,(?![^()]*\\)) *");
    private static final Pattern SHADOW_PARTS = Pattern.compile(" +(?![^()]*\\))");
    // The order of a layer's parts, each written as i (inset), l (length) or c (colour): the lengths stand together.
    private static final Pattern SHADOW_ORDER = Pattern.compile("[ic]*l{2,4}[ic]*");
    private static final String COLOR_PROBLEM =
            "must be a color: # and hex digits, a CSS color name, or a function such as rgb() or oklch()";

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
    public static Map<String, String> validateColors(List<NamedColor> colors) {
        Map<String, String> problems = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < colors.size(); i++) {
            NamedColor color = colors.get(i);
            String nameProblem = nameProblem(color.name());
            if (nameProblem == null && !names.add(color.name())) {
                nameProblem = "is the name of another color";
            }
            if (nameProblem != null) {
                problems.put("colors[" + i + "].name", nameProblem);
            }
            String valueProblem = color.value() == null ? COLOR_PROBLEM : colorProblem(color.value());
            if (valueProblem != null) {
                problems.put("colors[" + i + "].value", valueProblem);
            }
        }
        return problems;
    }

    /** What is wrong with a colour as it is written, or null. */
    private static String colorProblem(String value) {
        if (value.length() > MAX_LENGTH) {
            return TOO_LONG;
        }
        return ColorForm.matches(value) ? null : COLOR_PROBLEM;
    }

    /**
     * What is wrong with the name of one of a site's own colours, or null. A null name is a problem; so is one that a
     * built-in colour or the shade of a colour has.
     */
    private static String nameProblem(String name) {
        if (name != null && name.length() > MAX_LENGTH) {
            return TOO_LONG;
        }
        if (name == null || !COLOR_NAME.matcher(name).matches()) {
            return "must be a lower-case letter followed by at most 39 lower-case letters, digits or hyphens";
        }
        if (name.endsWith("-light") || name.endsWith("-dark")) {
            return "must not end in -light or -dark, which name a color's shades";
        }
        return BUILT_IN_COLORS.contains(name) ? "is the name of a built-in color" : null;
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
            case COLOR -> colorProblem(value);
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
            } else if (ColorForm.matches(part)) {
                kinds.append('c');
            } else {
                return false;
            }
        }
        return SHADOW_ORDER.matcher(kinds).matches()
                && kinds.indexOf("i") == kinds.lastIndexOf("i") && kinds.indexOf("c") == kinds.lastIndexOf("c");
    }

    /** Whether the number is from 1 to 2, both included. It must be well formed: anything else throws. */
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

    /** The number of a well-formed length, without its unit. */
    private static BigDecimal number(String length) {
        return new BigDecimal(length.substring(0, length.length() - unit(length).length()));
    }

    /** A colour, in the "colors" group. */
    private static ValueDefinition color(String name, String label, String defaultValue) {
        return new ValueDefinition(name, "colors", label, ValueKind.COLOR, defaultValue, false);
    }

    /** A length that always has a value. */
    private static ValueDefinition length(String name, String group, String label, String defaultValue) {
        return new ValueDefinition(name, group, label, ValueKind.LENGTH, defaultValue, false);
    }

    /** A length that a site may leave unset: it has no default, and the Sass works it out from other values. */
    private static ValueDefinition optionalLength(String name, String group, String label) {
        return new ValueDefinition(name, group, label, ValueKind.LENGTH, "", true);
    }

    /** A font of the "typography" group; its default is the key of a built-in font. */
    private static ValueDefinition font(String name, String label, String defaultValue) {
        return new ValueDefinition(name, "typography", label, ValueKind.FONT, defaultValue, false);
    }
}
