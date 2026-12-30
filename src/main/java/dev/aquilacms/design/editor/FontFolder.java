package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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

    /** The fonts that need no folder: what each is called on the screen, by key, in the order they are offered. */
    static final Map<String, String> BUILT_IN_FONTS = builtInFonts();
    // Narrower than what a font's key may be: no underscore and no full stop.
    private static final Pattern FAMILY_CHARACTERS = Pattern.compile("[\\p{L}\\p{N} -]+");
    // What could end the quoted Sass string a file name is written in or start interpolation in it, and what would
    // change the meaning of the url() the name ends up in.
    private static final String UNSAFE = "'\"\\#{}?%";
    // A font file in a format that is not read; it is reported, where any other file is passed over.
    private static final Pattern OTHER_FONT = Pattern.compile("(?i).*\\.(ttf|otf|woff|eot)", Pattern.DOTALL);

    private final Path fontsDirectory;

    public FontFolder(Path fontsDirectory) {
        this.fontsDirectory = fontsDirectory;
    }

    /**
     * The folders of the fonts folder, sorted by name; none when there is no fonts folder. A folder that cannot be a
     * family is listed with its problem and without files, and so is a {@code .woff2} file outside a family's folder.
     *
     * @param placed the weight and style given to a file by hand, by the file relative to the fonts folder; it wins
     *               over what the file's name says, also when another file's name says the same weight and style, and
     *               one for a file that is not there is ignored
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
                if (isWoff2(name)) {
                    families.add(refused(name, "is not read; a font file belongs in a folder that is named after its"
                            + " font family."));
                }
            } else if (BUILT_IN_FONTS.containsKey(name)) {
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

    /** The built-in font stacks, by key, in a map that keeps their order and cannot be changed. */
    private static Map<String, String> builtInFonts() {
        Map<String, String> fonts = new LinkedHashMap<>();
        fonts.put("system-sans", "System sans-serif");
        fonts.put("system-serif", "System serif");
        fonts.put("system-mono", "System monospace");
        return Collections.unmodifiableMap(fonts);
    }

    /** Whether a folder of this name can be a family. */
    static boolean isFamilyName(String name) {
        return FAMILY_CHARACTERS.matcher(name).matches() && DesignValues.FONT.matcher(name).matches()
                && !BUILT_IN_FONTS.containsKey(name);
    }

    /** Whether this is the name of a {@code .woff2} file that can be written into Sass. */
    static boolean isFontFileName(String name) {
        return isWoff2(name) && name.indexOf('/') < 0 && name.chars().noneMatch(FontFolder::isUnsafe);
    }

    /** Whether the name ends in {@code .woff2}, in whatever case. */
    private static boolean isWoff2(String name) {
        return name.regionMatches(true, name.length() - ".woff2".length(), ".woff2", 0, ".woff2".length());
    }

    /** Whether the character is unsafe in Sass or a message: in {@code UNSAFE}, a control character or a line break. */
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

    /** An entry of the fonts folder that is not a family: only its name as it can be shown, and why it is refused. */
    private static FontFamily refused(String entry, String reason) {
        String name = shown(entry);
        return new FontFamily(name, List.of(), List.of(), List.of(name + " " + reason));
    }

    /**
     * Reads one family's folder. Each {@code .woff2} file gets the weight and style it was given by hand or, without
     * that, the one its name says. When two files have the same, the one placed by hand wins, then the first by name;
     * the other is listed as unplaced with a problem. A file whose name says nothing is unplaced without one.
     */
    private static FontFamily family(String family, Path folder, Map<String, FontFace> placed) {
        List<String> files = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Path entry : entries(folder)) {
            String name = entry.getFileName().toString();
            String file = family + "/" + name;
            if (Files.isSymbolicLink(entry)) {
                problems.add(shown(file) + " is a link, which is not followed.");
            } else if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                problems.add(shown(file) + " is a folder; font files belong directly in " + family + ".");
            } else if (OTHER_FONT.matcher(name).matches()) {
                problems.add(shown(file) + " is not read; only WOFF2 fonts are.");
            } else if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS) || !isWoff2(name)) {
                // A licence, a readme or what the system left there.
                continue;
            } else if (!isFontFileName(name)) {
                problems.add(shown(file) + " has a character in its name that is not allowed; rename the file.");
            } else {
                files.add(file);
            }
        }

        Map<String, FontFace> faces = new LinkedHashMap<>();
        for (String file : files) {
            FontFace face = placed.containsKey(file)
                    ? new FontFace(placed.get(file).weight(), placed.get(file).style(), file)
                    : FontFileName.read(family, file.substring(family.length() + 1)).orElse(null);
            if (face != null) {
                faces.put(file, face);
            }
        }
        // The files placed by hand take their weight and style first, so that no file's name undoes that choice.
        Map<String, String> used = new HashMap<>();
        faces.values().stream().filter(face -> placed.containsKey(face.file()))
                .forEach(face -> used.putIfAbsent(weightAndStyle(face), face.file()));
        faces.values().forEach(face -> used.putIfAbsent(weightAndStyle(face), face.file()));

        List<FontFace> kept = new ArrayList<>();
        List<String> unplaced = new ArrayList<>();
        for (String file : files) {
            FontFace face = faces.get(file);
            String winner = face == null ? null : used.get(weightAndStyle(face));
            if (file.equals(winner)) {
                kept.add(face);
                continue;
            }
            unplaced.add(file);
            if (winner != null) {
                problems.add(winner + " and " + file + " are both " + weightAndStyle(face) + "; " + winner
                        + " is used.");
            }
        }
        return new FontFamily(family, List.copyOf(kept), List.copyOf(unplaced), List.copyOf(problems));
    }

    /** The weight and style as one text, to compare faces by and to name them in a problem. */
    private static String weightAndStyle(FontFace face) {
        return face.weight() + " " + face.style();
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
