package dev.aquilacms.design.editor;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the weight and the style of a font from its file's name, as font files are commonly named when downloaded. */
final class FontFileName {

    private static final String SUFFIX = ".woff2";
    private static final String VARIABLE_WEIGHT = "100 900";

    private static final Pattern VARIABLE = Pattern.compile("variable|wght|(?<![a-z])vf(?![a-z])");
    // The longest words first, so that "extrabold" is not read as "bold".
    private static final List<Map.Entry<Pattern, String>> WORDS = List.of(
            word("extra[ _-]?light", "200"), word("ultra[ _-]?light", "200"),
            word("extra[ _-]?bold", "800"), word("ultra[ _-]?bold", "800"),
            word("semi[ _-]?bold", "600"), word("demi[ _-]?bold", "600"), word("hairline", "100"),
            word("regular", "400"), word("normal", "400"), word("medium", "500"),
            word("black", "900"), word("heavy", "900"), word("light", "300"),
            word("thin", "100"), word("bold", "700"));
    private static final Pattern HUNDREDS = Pattern.compile("(?<![0-9])[1-9]00(?![0-9])");

    private FontFileName() {
    }

    /**
     * The face that a file of a family is, going by its name.
     *
     * @param familyName the name of the family's folder
     * @param fileName   the name of a {@code .woff2} file in it
     * @return empty when the name gives neither a weight nor italic
     */
    static Optional<FontFace> read(String familyName, String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(SUFFIX)) {
            name = name.substring(0, name.length() - SUFFIX.length());
        }
        name = withoutFamily(name, familyName.toLowerCase(Locale.ROOT));
        // Also found in "italic".
        boolean italic = name.contains("ital");
        String weight = weight(name);
        if (weight == null && !italic) {
            return Optional.empty();
        }
        return Optional.of(new FontFace(weight == null ? "400" : weight, italic ? "italic" : "normal",
                familyName + "/" + fileName));
    }

    /** The weight the name gives, or null. */
    private static String weight(String name) {
        if (VARIABLE.matcher(name).find()) {
            return VARIABLE_WEIGHT;
        }
        for (Map.Entry<Pattern, String> word : WORDS) {
            if (word.getKey().matcher(name).find()) {
                return word.getValue();
            }
        }
        Matcher number = HUNDREDS.matcher(name);
        return number.find() ? number.group() : null;
    }

    /**
     * The name without the family's name at its beginning, so that a word in that, such as the Black of Black Ops One,
     * is not taken for a weight. Spaces, hyphens and underscores are ignored in finding it.
     */
    private static String withoutFamily(String name, String family) {
        int end = 0;
        for (char expected : family.toCharArray()) {
            if (isSeparator(expected)) {
                continue;
            }
            while (end < name.length() && isSeparator(name.charAt(end))) {
                end++;
            }
            if (end == name.length() || name.charAt(end) != expected) {
                return name;
            }
            end++;
        }
        return name.substring(end);
    }

    private static boolean isSeparator(char c) {
        return c == ' ' || c == '-' || c == '_';
    }

    private static Map.Entry<Pattern, String> word(String pattern, String weight) {
        return Map.entry(Pattern.compile(pattern), weight);
    }
}
