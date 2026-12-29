package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A site's fonts folder, with one folder for each family and its {@code .woff2} files in that. It is only read, and no
 * link inside it is followed.
 */
public final class FontFolder {

    private static final Set<String> BUILT_IN_FONTS = Set.of("system-sans", "system-serif", "system-mono");
    // Narrower than what a font's key may be: no underscore and no full stop.
    private static final Pattern FAMILY_CHARACTERS = Pattern.compile("[\\p{L}\\p{N} -]+");
    // What could end the quoted Sass string a file name is written in, or start interpolation in it.
    private static final String UNSAFE = "'\"\\#{}";

    private final Path fontsDirectory;

    public FontFolder(Path fontsDirectory) {
        this.fontsDirectory = fontsDirectory;
    }

    /**
     * The folders of the fonts folder, sorted by name; none when there is no fonts folder. A folder that cannot be a
     * family is listed with its problem and without files.
     *
     * @param placed the weight and style given to a file by hand, by the file relative to the fonts folder; it wins
     *               over what the file's name says, and one for a file that is not there is ignored
     */
    public List<FontFamily> families(Map<String, FontFace> placed) {
        if (Files.notExists(fontsDirectory)) {
            return List.of();
        }
        List<FontFamily> families = new ArrayList<>();
        for (Path entry : entries(fontsDirectory)) {
            String name = entry.getFileName().toString();
            if (Files.isSymbolicLink(entry)) {
                families.add(refused(name, "is a link, which is not followed."));
            } else if (!Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                // A file beside the family folders belongs to no family.
                continue;
            } else if (BUILT_IN_FONTS.contains(name)) {
                families.add(refused(name, "has the name of a built-in font; give the folder another name."));
            } else if (!isFamilyName(name)) {
                families.add(refused(name, "must be named with letters, digits, spaces and hyphens only,"
                        + " beginning with a letter or a digit."));
            } else {
                families.add(family(name, entry, placed));
            }
        }
        return List.copyOf(families);
    }

    /** Whether a folder of this name can be a family. */
    static boolean isFamilyName(String name) {
        return FAMILY_CHARACTERS.matcher(name).matches() && DesignValues.FONT.matcher(name).matches()
                && !BUILT_IN_FONTS.contains(name);
    }

    /** Whether this is the name of a {@code .woff2} file that can be written into Sass. */
    static boolean isFontFileName(String name) {
        return isWoff2(name) && name.indexOf('/') < 0 && name.chars().noneMatch(FontFolder::isUnsafe);
    }

    private static boolean isWoff2(String name) {
        return name.regionMatches(true, name.length() - ".woff2".length(), ".woff2", 0, ".woff2".length());
    }

    private static boolean isUnsafe(int c) {
        // U+2028 and U+2029 are line breaks that are not control characters.
        return UNSAFE.indexOf(c) >= 0 || Character.isISOControl(c) || c == 0x2028 || c == 0x2029;
    }

    /** The name as it can be shown: a question mark for each character that is not safe to repeat. */
    private static String shown(String name) {
        StringBuilder shown = new StringBuilder();
        name.chars().forEach(c -> shown.append(isUnsafe(c) ? '?' : (char) c));
        return shown.toString();
    }

    private static FontFamily refused(String folder, String reason) {
        String name = shown(folder);
        return new FontFamily(name, List.of(), List.of(), List.of(name + " " + reason));
    }

    private static FontFamily family(String family, Path folder, Map<String, FontFace> placed) {
        Map<String, FontFace> faces = new LinkedHashMap<>();
        List<String> unplaced = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Path entry : entries(folder)) {
            String name = entry.getFileName().toString();
            String file = family + "/" + name;
            if (Files.isSymbolicLink(entry)) {
                problems.add(shown(file) + " is a link, which is not followed.");
            } else if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS) || !isWoff2(name)) {
                problems.add(shown(file) + " is not a .woff2 file.");
            } else if (!isFontFileName(name)) {
                problems.add(shown(file) + " has a character in its name that is not allowed; rename the file.");
            } else {
                FontFace face = placed.containsKey(file)
                        ? new FontFace(placed.get(file).weight(), placed.get(file).style(), file)
                        : FontFileName.read(family, name).orElse(null);
                if (face == null) {
                    unplaced.add(file);
                    continue;
                }
                FontFace first = faces.putIfAbsent(face.weight() + " " + face.style(), face);
                if (first != null) {
                    unplaced.add(file);
                    problems.add(first.file() + " and " + file + " are both " + face.weight() + " " + face.style()
                            + "; " + first.file() + " is used.");
                }
            }
        }
        return new FontFamily(family, List.copyOf(faces.values()), List.copyOf(unplaced), List.copyOf(problems));
    }

    /** What is directly in the folder, sorted by name. */
    private static List<Path> entries(Path folder) {
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.sorted(Comparator.comparing(entry -> entry.getFileName().toString())).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
