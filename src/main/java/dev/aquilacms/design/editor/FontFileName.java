package dev.aquilacms.design.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the weight and the style of a font from its file's name, as font files are commonly named when downloaded.
 *
 * <p>The name is read word by word, so that a weight inside another word, such as the black of Blackadder, says
 * nothing. A word ends at a space, hyphen, underscore, dot, comma or bracket, between a letter and a digit, and before
 * a capital that follows a small letter. A word counts when it is made of known words and nothing else, as
 * {@code bolditalic} is.
 *
 * <p>Two words depend on what is beside them. {@code normal} is the style in names such as {@code 500-normal}, so it
 * means 400 only when no other weight is named. {@code it} means italic only as a word directly after a weight, as in
 * {@code BoldIt}.
 */
final class FontFileName {

    private static final String SUFFIX = ".woff2";
    private static final String VARIABLE_WEIGHT = "100 900";
    private static final String SEPARATORS = " -_.,()[]{}";

    // The weight each word stands for.
    private static final Map<String, String> WEIGHTS = Map.ofEntries(
            Map.entry("thin", "100"), Map.entry("hairline", "100"),
            Map.entry("extralight", "200"), Map.entry("ultralight", "200"),
            Map.entry("light", "300"), Map.entry("regular", "400"), Map.entry("normal", "400"),
            Map.entry("medium", "500"), Map.entry("semibold", "600"), Map.entry("demibold", "600"),
            Map.entry("bold", "700"), Map.entry("extrabold", "800"), Map.entry("ultrabold", "800"),
            Map.entry("black", "900"), Map.entry("heavy", "900"));
    private static final Set<String> ITALIC = Set.of("italic", "ital");
    // The words that say a file is a variable font.
    private static final Set<String> VARIABLE = Set.of("variable", "wght", "vf");
    // The first halves of the compound weights, which may be written as a word of their own.
    private static final Set<String> FIRST_HALVES = Set.of("extra", "ultra", "semi", "demi");

    private FontFileName() {
    }

    /**
     * The face that a file of a family is, going by its name. A variable font holds every weight; otherwise the last
     * weight named is the one, {@code normal} aside. A number in hundreds is a weight, unless it follows a {@code v}
     * and so is a version.
     *
     * @param familyName the name of the family's folder
     * @param fileName   the name of a {@code .woff2} file in it
     * @return empty when the name gives neither a weight nor italic
     */
    static Optional<FontFace> read(String familyName, String fileName) {
        String name = fileName;
        if (name.regionMatches(true, name.length() - SUFFIX.length(), SUFFIX, 0, SUFFIX.length())) {
            name = name.substring(0, name.length() - SUFFIX.length());
        }
        List<String> words = words(withoutFamily(name, familyName.toLowerCase(Locale.ROOT)));

        String weight = null;
        boolean italic = false;
        boolean variable = false;
        boolean normal = false;
        // Whether the word before this one was a weight: where "it" means italic.
        boolean afterWeight = false;
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            if (word.matches("[1-9]00")) {
                afterWeight = i == 0 || !words.get(i - 1).equals("v");
                if (afterWeight) {
                    weight = word;
                }
                continue;
            }
            if (word.equals("it")) {
                italic |= afterWeight;
                afterWeight = false;
                continue;
            }
            // A first half and the word after it are tried as one weight, as in Extra-Bold, before the word on its own.
            List<String> known = List.of();
            if (FIRST_HALVES.contains(word) && i + 1 < words.size()) {
                known = knownWords(word + words.get(i + 1));
            }
            if (known.isEmpty()) {
                known = knownWords(word);
            } else {
                i++;
            }
            for (String part : known) {
                if (part.equals("normal")) {
                    normal = true;
                } else {
                    weight = WEIGHTS.getOrDefault(part, weight);
                }
                italic |= ITALIC.contains(part);
                variable |= VARIABLE.contains(part);
            }
            afterWeight = !known.isEmpty() && WEIGHTS.containsKey(known.getLast());
        }

        if (variable) {
            weight = VARIABLE_WEIGHT;
        } else if (weight == null && normal) {
            weight = WEIGHTS.get("normal");
        }
        if (weight == null && !italic) {
            return Optional.empty();
        }
        return Optional.of(new FontFace(weight == null ? "400" : weight, italic ? "italic" : "normal",
                familyName + "/" + fileName));
    }

    /** The words of a name, in small letters. */
    private static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= name.length(); i++) {
            boolean separator = i < name.length() && SEPARATORS.indexOf(name.charAt(i)) >= 0;
            if (i == name.length() || separator || i > start && startsWord(name.charAt(i - 1), name.charAt(i))) {
                if (i > start) {
                    words.add(name.substring(start, i).toLowerCase(Locale.ROOT));
                }
                start = separator ? i + 1 : i;
            }
        }
        return words;
    }

    /**
     * Whether a word starts at {@code c}, going by the character before it: a capital after a small letter, or a
     * change between letters and digits.
     */
    private static boolean startsWord(char before, char c) {
        return Character.isLowerCase(before) && Character.isUpperCase(c)
                || Character.isLetter(before) && Character.isDigit(c)
                || Character.isDigit(before) && Character.isLetter(c);
    }

    /** The known words that a word is made of, or none if any of it is left over. */
    private static List<String> knownWords(String word) {
        for (Set<String> kind : List.of(WEIGHTS.keySet(), ITALIC, VARIABLE)) {
            for (String known : kind) {
                if (!word.startsWith(known)) {
                    continue;
                }
                if (word.length() == known.length()) {
                    return List.of(known);
                }
                List<String> rest = knownWords(word.substring(known.length()));
                if (!rest.isEmpty()) {
                    List<String> all = new ArrayList<>(rest);
                    all.addFirst(known);
                    return all;
                }
            }
        }
        return List.of();
    }

    /**
     * The name without the family's name at its beginning, so that a word in that, such as the Black of Black Ops One,
     * is not taken for a weight. Case, spaces, hyphens and underscores are ignored in finding it.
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
            if (end == name.length() || Character.toLowerCase(name.charAt(end)) != expected) {
                return name;
            }
            end++;
        }
        return name.substring(end);
    }

    /** Whether the character is ignored in finding the family's name. */
    private static boolean isSeparator(char c) {
        return c == ' ' || c == '-' || c == '_';
    }
}
