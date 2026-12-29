package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ValuesFileTest {

    @TempDir
    Path folder;

    @Test
    void noFileGivesTheDefaults() {
        assertThat(values(file().read())).containsExactlyEntriesOf(DesignValues.defaults());
    }

    @Test
    void writesThenReadsTheSameValues() throws IOException {
        Map<String, String> written = DesignValues.defaults();
        written.put("color-primary", "#b3261e");
        written.put("font-heading", "Source Serif 4");
        written.put("shadow", "strong");
        Path path = folder.resolve("src/main/sass/_values.scss");

        new ValuesFile(path).write(written);

        assertThat(Files.readString(path))
                .startsWith("""
                        // Written by the Design screen of aquila-design. Values may be changed here by hand; other comments are not kept.
                        @forward 'aquila/design/tokens' with (
                          $color-primary: #b3261e,
                          $color-secondary: #6b4f9e,
                        """)
                .contains("  $font-heading: 'Source Serif 4',\n", "  $heading-scale: 1.25,\n")
                .endsWith("""
                          $shadow: strong,
                          $font-families: ()
                        );
                        """);
        assertThat(values(new ValuesFile(path).read())).containsExactlyEntriesOf(written);

        // A value that could close the map never reaches the file.
        String before = Files.readString(path);
        written.put("space", "8px); @debug (1");
        assertThatIllegalArgumentException().isThrownBy(() -> new ValuesFile(path).write(written));
        written.put("space", "8px");
        written.put("font-text", "#{1}");
        assertThatIllegalArgumentException().isThrownBy(() -> new ValuesFile(path).write(written));
        written.put("font-text", "system-sans");
        written.put("color-brand", "#123456");
        assertThatIllegalArgumentException().isThrownBy(() -> new ValuesFile(path).write(written));
        assertThat(Files.readString(path)).isEqualTo(before);
    }

    @Test
    void readsAnyOrderAndSpacing() throws IOException {
        Map<String, String> values = values(read("""
                /* merged by hand, with a ) and a ' in the comment */
                @forward "aquila/design/tokens" with($shadow:none,
                    $font-families: ('Inter': (('file': 'Inter/400.woff2', 'weight': '400'),)),
                  $font-text :
                      "Inter", // the body's font
                  $color-primary:    #000,
                )"""));

        assertThat(values).containsEntry("shadow", "none").containsEntry("font-text", "Inter")
                .containsEntry("color-primary", "#000").hasSize(21);
    }

    @Test
    void missingNameTakesTheDefault() throws IOException {
        Map<String, String> values = values(read("@forward 'aquila/design/tokens' with ($radius: 0px);\n"));

        assertThat(values).containsEntry("radius", "0px").containsEntry("space", "8px").hasSize(21);
    }

    @Test
    void unknownNameIsReportedNotDropped() throws IOException {
        String content = "@forward 'aquila/design/tokens' with ($color-brand: #123456);\n";

        ValuesFile.Unreadable unreadable = unreadable(read(content));

        assertThat(unreadable.content()).isEqualTo(content);
        assertThat(unreadable.problems()).singleElement().asString().contains("color-brand");
    }

    @Test
    void expressionIsReportedNotDropped() throws IOException {
        assertThat(unreadable(read("""
                @forward 'aquila/design/tokens' with (
                  $color-primary: color.adjust(#000, $lightness: 10%),
                  $space: 4px * 2
                );
                """)).problems()).hasSize(2)
                .anySatisfy(problem -> assertThat(problem).contains("color-primary"))
                .anySatisfy(problem -> assertThat(problem).contains("space"));
    }

    @Test
    void aSecondStatementIsReported() throws IOException {
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px);\n$gap: 2px;\n"))
                .problems()).hasSize(1);
        assertThat(unreadable(read("@use 'sass:color';\n@forward 'aquila/design/tokens';\n")).problems())
                .hasSize(1);
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px")).problems()).hasSize(1);
    }

    @Test
    void aBareForwardGivesTheDefaults() throws IOException {
        assertThat(values(read("@forward 'aquila/design/tokens';\n")))
                .containsExactlyEntriesOf(DesignValues.defaults());
    }

    @Test
    void aMissingCommaAfterTheFontFamiliesIsReported() throws IOException {
        for (String after : new String[] {
                "\n  $color-primary: #b3261e",
                "\n  $color-brand: #123456",
                "\n<<<<<<< HEAD\n  $color-primary: #000\n=======\n  $color-primary: #111\n>>>>>>> b",
                "; $color-brand: #123456",
                "\n  $color-brand: (#123456)"}) {
            String content = "@forward 'aquila/design/tokens' with (\n  $font-families: ()" + after + "\n);\n";

            assertThat(unreadable(read(content)).problems()).as(content).isNotEmpty()
                    .first().asString().contains("$font-families");
        }
    }

    private ValuesFile file() {
        return new ValuesFile(folder.resolve("_values.scss"));
    }

    private ValuesFile.Reading read(String content) throws IOException {
        Files.writeString(folder.resolve("_values.scss"), content);
        return file().read();
    }

    private static Map<String, String> values(ValuesFile.Reading reading) {
        assertThat(reading).isInstanceOf(ValuesFile.Values.class);
        return ((ValuesFile.Values) reading).values();
    }

    private static ValuesFile.Unreadable unreadable(ValuesFile.Reading reading) {
        assertThat(reading).isInstanceOf(ValuesFile.Unreadable.class);
        return (ValuesFile.Unreadable) reading;
    }
}
