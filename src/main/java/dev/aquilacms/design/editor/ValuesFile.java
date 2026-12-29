package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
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
    }

    /**
     * What a readable file holds.
     *
     * @param values  all the values, by name, in definition order: those in the file and the defaults of those that are
     *                not; an optional value that is not set is empty
     * @param colours the site's own colours, in the order of the file
     */
    public record Values(Map<String, String> values, List<NamedColour> colours) implements Reading {
    }

    /** A file that cannot be read as values: its text, and what is wrong with it. */
    public record Unreadable(String content, List<String> problems) implements Reading {
    }

    private static final String HEADER = "// Written by the Design screen of aquila-design. "
            + "Values may be changed here by hand; other comments are not kept.\n";
    private static final String TOKENS = "aquila/design/tokens";
    private static final String COLOURS = "colors";
    private static final String FONT_FAMILIES = "font-families";

    // The start of the statement, up to and including the "(" of "with (" or, without one, up to what follows the URL.
    private static final Pattern START = Pattern.compile(
            "\\s*@forward\\s*(?:'" + TOKENS + "'|\"" + TOKENS + "\")\\s*(with\\s*\\()?");
    private static final Pattern END = Pattern.compile("\\s*;?\\s*");
    private static final Pattern ENTRY = Pattern.compile("\\$([A-Za-z0-9_-]+)\\s*:(.*)", Pattern.DOTALL);
    private static final Pattern MAP_ENTRY =
            Pattern.compile("('[^'\\\\]*'|\"[^\"\\\\]*\"|[A-Za-z0-9_-]+)\\s*:(.*)", Pattern.DOTALL);
    // The semicolon that ends the statement itself.
    private static final Pattern SEMICOLON = Pattern.compile("^\\s*;");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    private final Path file;

    public ValuesFile(Path file) {
        this.file = file;
    }

    /** Reads the file; when there is none, every value is its default. */
    public Reading read() {
        if (Files.notExists(file)) {
            return new Values(Collections.unmodifiableMap(DesignValues.defaults()), List.of());
        }
        String content;
        try {
            content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, String> values = DesignValues.defaults();
        List<NamedColour> colours = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        parse(content, values, colours, problems);
        return problems.isEmpty()
                ? new Values(Collections.unmodifiableMap(values), List.copyOf(colours))
                : new Unreadable(content, List.copyOf(problems));
    }

    /**
     * Replaces the file with these values, in one step: a reader sees the old file or the new one.
     *
     * @param values  the values, by name; an optional one that is absent or empty is left out of the file
     * @param colours the site's own colours
     * @throws IllegalArgumentException when a name is missing or unknown, or a value or a colour is not written as its
     *                                  kind is; nothing is written then
     */
    public void write(Map<String, String> values, List<NamedColour> colours) {
        Map<String, String> problems = DesignValues.formProblems(values);
        problems.putAll(DesignValues.validateColours(colours));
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
        appendEntry(content, COLOURS, colours.stream()
                .map(colour -> "'" + colour.name() + "': " + colour.value())
                .collect(Collectors.joining(", ", "(", ")")));
        appendEntry(content, FONT_FAMILIES, "()");
        replaceFile(content.append(");\n").toString());
    }

    private static void appendEntry(StringBuilder content, String name, String value) {
        content.append("  $").append(name).append(": ").append(value).append(",\n");
    }

    /** Writes a temporary file next to the values file and moves it over it. */
    private void replaceFile(String content) {
        Path target = file.toAbsolutePath();
        Path temporary = target.resolveSibling("." + target.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try {
                // Not Files.createTempFile, which would leave the values file readable by its owner only.
                Files.writeString(temporary, content, StandardOpenOption.CREATE_NEW);
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Puts the file's values over the defaults, takes its colours, and collects what is wrong with it. */
    private static void parse(String content, Map<String, String> values, List<NamedColour> colours,
            List<String> problems) {
        // A byte order mark, which some editors put first.
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        String code = withoutComments(text);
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
            end = split(code, end, entries);
            readEntries(entries, values, colours, problems);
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

    /** The text with each comment replaced by a space, or null when a comment or a quoted text is not closed. */
    private static String withoutComments(String text) {
        StringBuilder code = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\'' || c == '"') {
                int end = endOfQuoted(text, i);
                if (end < 0) {
                    return null;
                }
                code.append(text, i, end);
                i = end;
            } else if (text.startsWith("//", i)) {
                while (i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                    i++;
                }
                code.append(' ');
            } else if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                if (end < 0) {
                    return null;
                }
                code.append(' ');
                i = end + 2;
            } else {
                code.append(c);
                i++;
            }
        }
        return code.toString();
    }

    /** The position after the quote that closes the one at {@code start}, or -1. */
    private static int endOfQuoted(String text, int start) {
        for (int i = start + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == text.charAt(start)) {
                return i + 1;
            } else if (c == '\n' || c == '\r') {
                return -1;
            }
        }
        return -1;
    }

    /**
     * Splits what follows "with (" at the commas that are not inside brackets or quotes.
     *
     * @return the position after the closing bracket, or -1 when there is none
     */
    private static int split(String code, int from, List<String> entries) {
        int depth = 0;
        int entryStart = from;
        for (int i = from; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '\'' || c == '"') {
                i = endOfQuoted(code, i) - 1;
            } else if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (depth > 0 && (c == ')' || c == ']' || c == '}')) {
                depth--;
            } else if (c == ')') {
                String last = code.substring(entryStart, i).strip();
                // Nothing after the last comma is not an entry.
                if (!last.isEmpty()) {
                    entries.add(last);
                }
                return i + 1;
            } else if (depth == 0 && c == ',') {
                entries.add(code.substring(entryStart, i).strip());
                entryStart = i + 1;
            }
        }
        return -1;
    }

    private static void readEntries(List<String> entries, Map<String, String> values, List<NamedColour> colours,
            List<String> problems) {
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
                    problems.add("$" + name + " " + problem + ", not: " + written);
                }
            } else if (name.equals(COLOURS)) {
                readColours(written, colours, problems);
            } else if (!name.equals(FONT_FAMILIES)) {
                problems.add("$" + name + " is not a value of the design system.");
            } else if (!isBracketed(written)) {
                // What is in the brackets is not read; anything after them would be lost unseen.
                problems.add("$" + name + " must be one list in brackets, followed by a comma or the end of the"
                        + " list, not: " + written);
            }
        }
    }

    /** Takes the colours of a {@code $colors} map, or says why it cannot be read. */
    private static void readColours(String written, List<NamedColour> colours, List<String> problems) {
        if (!isBracketed(written)) {
            problems.add("$" + COLOURS + " must be a map of names and colours in brackets, not: " + written);
            return;
        }
        List<String> entries = new ArrayList<>();
        split(written, 1, entries);
        List<NamedColour> found = new ArrayList<>();
        for (String entry : entries) {
            Matcher matcher = MAP_ENTRY.matcher(entry);
            // Unquoted, these three are not text to Sass.
            if (!matcher.matches() || Set.of("null", "true", "false").contains(matcher.group(1))) {
                problems.add("$" + COLOURS + " holds what is not \"name: colour\": " + written);
                return;
            }
            found.add(new NamedColour(unquoted(matcher.group(1)), matcher.group(2).strip()));
        }
        DesignValues.validateColours(found).forEach((key, problem) -> {
            int index = Integer.parseInt(key.substring(key.indexOf('[') + 1, key.indexOf(']')));
            problems.add("$" + COLOURS + ": " + entries.get(index) + " cannot be read; the "
                    + key.substring(key.indexOf('.') + 1) + " " + problem + ".");
        });
        colours.addAll(found);
    }

    /** Whether the text is one pair of round brackets and what is in them. */
    private static boolean isBracketed(String written) {
        return written.startsWith("(") && split(written, 1, new ArrayList<>()) == written.length();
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
                && endOfQuoted(written, 0) == written.length();
    }

    private static String unquoted(String written) {
        return isQuoted(written) ? written.substring(1, written.length() - 1) : written;
    }
}
