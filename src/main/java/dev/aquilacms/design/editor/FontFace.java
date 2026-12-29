package dev.aquilacms.design.editor;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * One font file of a family, and what it is used for.
 *
 * @param weight {@code 100} to {@code 900} in hundreds, or {@code 100 900} for a variable font
 * @param style  {@code normal} or {@code italic}
 * @param file   the file, relative to the fonts folder, with forward slashes
 */
public record FontFace(String weight, String style, String file) {

    private static final Pattern WEIGHT = Pattern.compile("[1-9]00|100 900");
    private static final Set<String> STYLES = Set.of("normal", "italic");

    /** Whether the weight and the style are ones a face can have. */
    boolean hasWeightAndStyle() {
        return weight != null && WEIGHT.matcher(weight).matches() && style != null && STYLES.contains(style);
    }

    /** Whether this can be written as a face of the family: each part has its form, and the file is in its folder. */
    boolean isFaceOf(String family) {
        String folder = family + "/";
        return hasWeightAndStyle()
                && file != null && file.startsWith(folder)
                && FontFolder.isFontFileName(file.substring(folder.length()));
    }
}
