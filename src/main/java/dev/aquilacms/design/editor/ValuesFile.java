package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** All the values, by name, in definition order: those in the file and the defaults of those that are not. */
    public record Values(Map<String, String> values) implements Reading {
    }

    /** A file that cannot be read as values: its text, and what is wrong with it. */
    public record Unreadable(String content, List<String> problems) implements Reading {
    }

    private static final String HEADER = "// Written by the Design screen of aquila-design. "
            + "Values may be changed here by hand; other comments are not kept.\n";
    private static final String TOKENS = "aquila/design/tokens";
    private static final String FONT_FAMILIES = "font-families";

    // The start of the statement, up to and including the "(" of "with (" or, without one, up to what follows the URL.
    private static final Pattern START = Pattern.compile(
            "\\s*@forward\\s*(?:'" + TOKENS + "'|\"" + TOKENS + "\")\\s*(with\\s*\\()?");
    private static final Pattern END = Pattern.compile("\\s*;?\\s*");
    private static final Pattern ENTRY = Pattern.compile("\\$([A-Za-z0-9_-]+)\\s*:(.*)", Pattern.DOTALL);
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    private final Path file;

    public ValuesFile(Path file) {
        this.file = file;
    }

    /** Reads the file; when there is none, every value is its default. */
    public Reading read() {
        if (Files.notExists(file)) {
            return new Values(Collections.unmodifiableMap(DesignValues.defaults()));
        }
        String content;
        try {
            content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, String> values = DesignValues.defaults();
        List<String> problems = new ArrayList<>();
        parse(content, values, problems);
        return problems.isEmpty()
                ? new Values(Collections.unmodifiableMap(values))
                : new Unreadable(content, List.copyOf(problems));
    }

    /**
     * Replaces the file with these values.
     *
     * @param values all the values, by name
     * @throws IllegalArgumentException when a name is missing or unknown, or a value is not written as its kind is;
     *                                  nothing is written then
     */
    public void write(Map<String, String> values) {
        Map<String, String> problems = DesignValues.formProblems(values);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("These values cannot be written: " + problems);
        }
        String entries = DesignValues.DEFINITIONS.stream()
                .map(definition -> {
                    String value = values.get(definition.name());
                    String written = definition.kind() == ValueKind.FONT ? "'" + value + "'" : value;
                    return "  $" + definition.name() + ": " + written + ",\n";
                })
                .collect(Collectors.joining());
        String content = HEADER + "@forward '" + TOKENS + "' with (\n" + entries
                + "  $" + FONT_FAMILIES + ": ()\n);\n";
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Puts the file's values over the defaults, and collects what is wrong with it. */
    private static void parse(String content, Map<String, String> values, List<String> problems) {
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
            if (end < 0) {
                problems.add("The brackets after \"with\" are not closed.");
                return;
            }
            readEntries(entries, values, problems);
        }
        if (!END.matcher(code.substring(end)).matches()) {
            problems.add("Only the one @forward statement can be read, but the file holds more: "
                    + code.substring(end).strip());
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

    private static void readEntries(List<String> entries, Map<String, String> values, List<String> problems) {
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
                String value = literal(definition.kind(), written);
                String problem = value == null ? "must be a plain value" : DesignValues.formProblem(definition, value);
                if (problem == null) {
                    values.put(name, value);
                } else {
                    problems.add("$" + name + " " + problem + ", not: " + written);
                }
            } else if (!name.equals(FONT_FAMILIES)) {
                problems.add("$" + name + " is not a value of the design system.");
            } else if (!isBracketed(written)) {
                // What is in the brackets is not read; anything after them would be lost unseen.
                problems.add("$" + name + " must be one list in brackets, followed by a comma or the end of the"
                        + " list, not: " + written);
            }
        }
    }

    /** Whether the text is one pair of round brackets and what is in them. */
    private static boolean isBracketed(String written) {
        return written.startsWith("(") && split(written, 1, new ArrayList<>()) == written.length();
    }

    /**
     * The value that the Sass text stands for. A font or a choice may be quoted; a font that is not must be a single
     * word that Sass reads as text.
     *
     * @return null when the text cannot be the value of this kind
     */
    private static String literal(ValueKind kind, String written) {
        if (kind != ValueKind.FONT && kind != ValueKind.CHOICE) {
            return written;
        }
        if (written.length() >= 2 && (written.startsWith("'") || written.startsWith("\""))
                && endOfQuoted(written, 0) == written.length()) {
            return written.substring(1, written.length() - 1);
        }
        boolean word = IDENTIFIER.matcher(written).matches() && !Set.of("null", "true", "false").contains(written);
        return word ? written : null;
    }
}
