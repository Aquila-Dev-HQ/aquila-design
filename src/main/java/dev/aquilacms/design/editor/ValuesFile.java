package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A site's values file: one {@code @forward} of the design system's tokens, with the site's values. A file holding
 * anything else is reported as unreadable rather than read in part, so that writing it cannot lose what it says.
 */
public final class ValuesFile {

    /** What the file holds. */
    public sealed interface Reading permits Values, Unreadable {

        /** Tells the file apart from any other content: a hash of its bytes, or {@code none} when there is no file. */
        String fingerprint();
    }

    /**
     * What a readable file holds.
     *
     * @param values all the values, by name, in definition order: those in the file and the defaults of those that are
     *               not; an optional value that is not set is empty
     * @param colors the site's own colours, in the order of the file
     * @param faces  the faces of the font families the file declares, in the order of the file
     */
    public record Values(String fingerprint, Map<String, String> values, List<NamedColor> colors,
            List<FontFace> faces) implements Reading {
    }

    /** A file that cannot be read as values: its text, and what is wrong with it. */
    public record Unreadable(String fingerprint, String content, List<String> problems) implements Reading {
    }

    // The comment a written file begins with.
    private static final String HEADER = "// Written by the Design screen of aquila-design. "
            + "Values may be changed here by hand; other comments are not kept.\n";
    // The design system's module that the file forwards, as Sass loads it.
    private static final String TOKENS = "aquila/design/tokens";
    // The two variables that are maps and not single values: $colors here, and $font-families below.
    private static final String COLORS = "colors";
    // The fingerprint when there is no file.
    private static final String NO_FILE = "none";
    private static final String FONT_FAMILIES = "font-families";

    // The start of the statement, up to and including the "(" of "with (" or, without one, up to what follows the URL.
    private static final Pattern START = Pattern.compile(
            "\\s*@forward\\s*(?:'" + TOKENS + "'|\"" + TOKENS + "\")\\s*(with\\s*\\()?");
    // What may follow the statement: a semicolon at most.
    private static final Pattern END = Pattern.compile("\\s*;?\\s*");
    // One "$name: value" of the list after "with"; the value may run over several lines.
    private static final Pattern ENTRY = Pattern.compile("\\$([A-Za-z0-9_-]+)\\s*:(.*)", Pattern.DOTALL);
    // One "key: value" of a Sass map, the key quoted or a plain word.
    private static final Pattern MAP_ENTRY =
            Pattern.compile("('[^'\\\\]*'|\"[^\"\\\\]*\"|[A-Za-z0-9_-]+)\\s*:(.*)", Pattern.DOTALL);
    // The semicolon that ends the statement itself.
    private static final Pattern SEMICOLON = Pattern.compile("^\\s*;");
    // A font written without quotes: one word.
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    private final Path file;

    public ValuesFile(Path file) {
        this.file = file;
    }

    /** Reads the file; when there is none, every value is its default. */
    public Reading read() {
        if (Files.notExists(file)) {
            return new Values(NO_FILE, Collections.unmodifiableMap(DesignValues.defaults()), List.of(), List.of());
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String fingerprint = fingerprint(bytes);
        String content = new String(bytes, StandardCharsets.UTF_8);
        Map<String, String> values = DesignValues.defaults();
        List<NamedColor> colors = new ArrayList<>();
        List<FontFace> faces = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        parse(content, values, colors, faces, problems);
        return problems.isEmpty()
                ? new Values(fingerprint, Collections.unmodifiableMap(values), List.copyOf(colors),
                        List.copyOf(faces))
                : new Unreadable(fingerprint, content, List.copyOf(problems));
    }

    /**
     * Replaces the file with these values, in one step: a reader sees the old file or the new one.
     *
     * @param values   the values, by name; an optional one that is absent or empty is left out of the file
     * @param colors   the site's own colours
     * @param families the font families; each with at least one face is declared, the others are left out
     * @return the fingerprint of the file as it was written
     * @throws IllegalArgumentException when a name is missing or unknown, a value or a colour is not written as its
     *                                  kind is, or a family or a face cannot be written; nothing is written then
     */
    public String write(Map<String, String> values, List<NamedColor> colors, List<FontFamily> families) {
        Map<String, String> problems = DesignValues.formProblems(values);
        problems.putAll(DesignValues.validateColors(colors));
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("These values cannot be written: " + problems);
        }
        StringBuilder content = new StringBuilder(HEADER).append("@forward '" + TOKENS + "' with (\n");
        for (ValueDefinition definition : DesignValues.DEFINITIONS) {
            String value = values.get(definition.name());
            if (value == null || value.isEmpty()) {
                continue;
            }
            boolean quoted = definition.kind() == ValueKind.FONT || definition.kind() == ValueKind.SHADOW;
            appendEntry(content, definition.name(), quoted ? "'" + value + "'" : value);
        }
        appendEntry(content, COLORS, colors.stream()
                .map(color -> "'" + color.name() + "': " + color.value())
                .collect(Collectors.joining(", ", "(", ")")));
        appendEntry(content, FONT_FAMILIES, fontFamilies(families));
        byte[] bytes = content.append(");\n").toString().getBytes(StandardCharsets.UTF_8);
        replaceFile(bytes);
        return fingerprint(bytes);
    }

    /** The SHA-256 hash of the file's bytes, in hex digits. */
    private static String fingerprint(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }

    /** The {@code $font-families} map of the families that have a face. */
    private static String fontFamilies(List<FontFamily> families) {
        Set<String> names = new HashSet<>();
        Set<String> files = new HashSet<>();
        List<String> entries = new ArrayList<>();
        for (FontFamily family : families) {
            if (family.faces().isEmpty()) {
                continue;
            }
            String name = family.name();
            if (!FontFolder.isFamilyName(name) || !names.add(name)
                    || !family.faces().stream().allMatch(face -> face.isFaceOf(name) && files.add(face.file()))) {
                throw new IllegalArgumentException("This font family cannot be written: " + family);
            }
            String faces = family.faces().stream()
                    .map(face -> "(weight: " + face.weight() + ", style: " + face.style() + ", file: '" + face.file()
                            + "')")
                    .collect(Collectors.joining(", "));
            // Without a comma after it, Sass reads a single map in brackets as that map, not as a list of one.
            entries.add("'" + name + "': (" + faces + (family.faces().size() == 1 ? ",)" : ")"));
        }
        return "(" + String.join(", ", entries) + ")";
    }

    /** Adds one indented {@code $name: value,} line. */
    private static void appendEntry(StringBuilder content, String name, String value) {
        content.append("  $").append(name).append(": ").append(value).append(",\n");
    }

    /** Writes a temporary file next to the values file and moves it over it. */
    private void replaceFile(byte[] content) {
        Path target = file.toAbsolutePath();
        Path temporary = target.resolveSibling("." + target.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try {
                // Not Files.createTempFile, which would leave the values file readable by its owner only.
                Files.write(temporary, content, StandardOpenOption.CREATE_NEW);
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Puts the file's values over the defaults, takes its colours and faces, and collects what is wrong with it. */
    private static void parse(String content, Map<String, String> values, List<NamedColor> colors,
            List<FontFace> faces, List<String> problems) {
        // A byte order mark, which some editors put first.
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        String code = SassText.withoutComments(text);
        if (code == null) {
            problems.add("A comment or a quoted text is not closed.");
            return;
        }
        Matcher start = START.matcher(code);
        if (!start.lookingAt()) {
            problems.add("The file must begin with @forward '" + TOKENS + "'.");
            return;
        }
        int end = start.end();
        if (start.group(1) != null) {
            List<String> entries = new ArrayList<>();
            end = SassText.split(code, end, entries);
            readEntries(entries, values, colors, faces, problems);
            if (end < 0) {
                problems.add("The brackets after \"with\" are not closed.");
                return;
            }
        }
        if (!END.matcher(code.substring(end)).matches()) {
            problems.add("Only the one @forward statement can be read, but the file holds more: "
                    + SEMICOLON.matcher(code.substring(end)).replaceFirst("").strip());
        }
    }

    /**
     * Reads the {@code $name: value} entries: a value of the design system goes over its default, {@code $colors} and
     * {@code $font-families} are read as maps, and an optional value written as {@code null} is unset. Anything else, a
     * name set twice included, is a problem.
     */
    private static void readEntries(List<String> entries, Map<String, String> values, List<NamedColor> colors,
            List<FontFace> faces, List<String> problems) {
        Map<String, ValueDefinition> definitions = new LinkedHashMap<>();
        DesignValues.DEFINITIONS.forEach(definition -> definitions.put(definition.name(), definition));
        Set<String> seen = new HashSet<>();
        for (String entry : entries) {
            Matcher matcher = ENTRY.matcher(entry);
            if (!matcher.matches()) {
                problems.add(entry.isEmpty() ? "There is a comma with nothing before it."
                        : "This is not \"$name: value\": " + entry);
                continue;
            }
            String name = matcher.group(1);
            String written = matcher.group(2).strip();
            ValueDefinition definition = definitions.get(name);
            if (!seen.add(name)) {
                problems.add("$" + name + " is set more than once.");
            } else if (definition != null) {
                boolean unset = definition.optional() && written.equals("null");
                String value = unset ? "" : literal(definition.kind(), written);
                String problem = value == null ? "must be a plain value"
                        : unset ? null : DesignValues.formProblem(definition, value);
                if (problem == null) {
                    values.put(name, value);
                } else {
                    problems.add("$" + name + " " + problem
                            // What is only too long is not repeated.
                            + (problem.startsWith("must ") ? ", not: " + written : "."));
                }
            } else if (name.equals(COLORS)) {
                readColors(written, colors, problems);
            } else if (name.equals(FONT_FAMILIES)) {
                readFontFamilies(written, faces, problems);
            } else {
                problems.add("$" + name + " is not a value of the design system.");
            }
        }
    }

    /** Takes the colours of a {@code $colors} map, or says why it cannot be read. */
    private static void readColors(String written, List<NamedColor> colors, List<String> problems) {
        if (!isBracketed(written)) {
            problems.add("$" + COLORS + " must be a map of names and colors in brackets, not: " + written);
            return;
        }
        List<String> entries = new ArrayList<>();
        SassText.split(written, 1, entries);
        List<NamedColor> found = new ArrayList<>();
        for (String entry : entries) {
            Matcher matcher = MAP_ENTRY.matcher(entry);
            // Unquoted, these three are not text to Sass.
            if (!matcher.matches() || Set.of("null", "true", "false").contains(matcher.group(1))) {
                problems.add("$" + COLORS + " holds what is not \"name: color\": " + written);
                return;
            }
            found.add(new NamedColor(unquoted(matcher.group(1)), matcher.group(2).strip()));
        }
        DesignValues.validateColors(found).forEach((key, problem) -> {
            int index = Integer.parseInt(key.substring(key.indexOf('[') + 1, key.indexOf(']')));
            problems.add("$" + COLORS + ": " + entries.get(index) + " cannot be read; the "
                    + key.substring(key.indexOf('.') + 1) + " " + problem + ".");
        });
        colors.addAll(found);
    }

    /** Takes the faces of a {@code $font-families} map, or says why it cannot be read. */
    private static void readFontFamilies(String written, List<FontFace> faces, List<String> problems) {
        if (!isBracketed(written)) {
            problems.add("$" + FONT_FAMILIES + " must be a map of families and their faces in brackets, followed by a"
                    + " comma or the end of the list, not: " + written);
            return;
        }
        Set<String> names = new HashSet<>();
        Set<String> files = new HashSet<>();
        for (String entry : inBrackets(written)) {
            Matcher matcher = MAP_ENTRY.matcher(entry);
            String name = matcher.matches() && isQuoted(matcher.group(1)) ? unquoted(matcher.group(1)) : null;
            String list = name == null ? "" : matcher.group(2).strip();
            List<String> maps = isBracketed(list) ? inBrackets(list) : List.of();
            List<FontFace> found = maps.stream().map(ValuesFile::face).toList();
            if (name == null || !FontFolder.isFamilyName(name) || !names.add(name) || found.isEmpty()
                    || !found.stream().allMatch(
                            face -> face != null && face.isFaceOf(name) && files.add(face.file()))) {
                problems.add("$" + FONT_FAMILIES + " holds what cannot be read as a font family and its faces: "
                        + entry);
                return;
            }
            faces.addAll(found);
        }
    }

    /** The face a {@code (weight: ..., style: ..., file: '...')} map stands for, or null when it is not such a map. */
    private static FontFace face(String written) {
        if (!isBracketed(written)) {
            return null;
        }
        Map<String, String> parts = new LinkedHashMap<>();
        for (String entry : inBrackets(written)) {
            Matcher matcher = MAP_ENTRY.matcher(entry);
            if (!matcher.matches()
                    || parts.put(unquoted(matcher.group(1)), matcher.group(2).strip()) != null) {
                return null;
            }
        }
        if (!parts.keySet().equals(Set.of("weight", "style", "file")) || !isQuoted(parts.get("file"))) {
            return null;
        }
        // The two weights of a variable font may have any space between them.
        String weight = unquoted(parts.get("weight")).replaceAll("\\s+", " ");
        return new FontFace(weight, unquoted(parts.get("style")), unquoted(parts.get("file")));
    }

    /** The entries of a text that is one pair of round brackets and what is in them. */
    private static List<String> inBrackets(String written) {
        List<String> entries = new ArrayList<>();
        SassText.split(written, 1, entries);
        return entries;
    }

    /** Whether the text is one pair of round brackets and what is in them. */
    private static boolean isBracketed(String written) {
        return written.startsWith("(") && SassText.split(written, 1, new ArrayList<>()) == written.length();
    }

    /**
     * The value that the Sass text stands for. A shadow is a quoted text or the word {@code none}. A font may be quoted;
     * one that is not must be a single word that Sass reads as text.
     *
     * @return null when the text cannot be the value of this kind
     */
    private static String literal(ValueKind kind, String written) {
        if (kind != ValueKind.FONT && kind != ValueKind.SHADOW) {
            return written;
        }
        if (isQuoted(written)) {
            return unquoted(written);
        }
        boolean word = kind == ValueKind.SHADOW
                ? written.equals("none")
                : IDENTIFIER.matcher(written).matches() && !Set.of("null", "true", "false").contains(written);
        return word ? written : null;
    }

    /** Whether the whole text is one quoted text. */
    private static boolean isQuoted(String written) {
        return (written.startsWith("'") || written.startsWith("\""))
                && SassText.endOfQuoted(written, 0) == written.length();
    }

    /** The text without the quotes around it; a text that is not quoted is returned as it is. No escape is resolved. */
    private static String unquoted(String written) {
        return isQuoted(written) ? written.substring(1, written.length() - 1) : written;
    }
}
