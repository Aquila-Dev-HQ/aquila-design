package dev.aquilacms.design.editor;

import java.util.List;

/** Finds the comments, quoted texts, brackets and commas of Sass text. */
final class SassText {

    private SassText() {
    }

    /** The text with each comment replaced by a space, or null when a comment or a quoted text is not closed. */
    static String withoutComments(String text) {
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
    static int endOfQuoted(String text, int start) {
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
     * <p>Every quoted text from {@code from} on must be closed, as it is in what {@link #withoutComments(String)}
     * returns: an open one ends in a {@link StringIndexOutOfBoundsException}.
     *
     * @param from    the position after the opening bracket
     * @param entries takes the entries, stripped; an empty one stands for a comma with nothing before it
     * @return the position after the closing bracket, or -1 when there is none
     */
    static int split(String code, int from, List<String> entries) {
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
}
