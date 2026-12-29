package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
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
        written.put("shadow", "none");
        Path path = folder.resolve("src/main/sass/_values.scss");

        new ValuesFile(path).write(written, List.of(), List.of());

        assertThat(Files.readString(path))
                .startsWith("""
                        // Written by the Design screen of aquila-design. Values may be changed here by hand; other comments are not kept.
                        @forward 'aquila/design/tokens' with (
                          $color-primary: #b3261e,
                          $color-secondary: #6b4f9e,
                        """)
                .contains("  $font-heading: 'Source Serif 4',\n", "  $heading-scale: 1.25,\n")
                .endsWith("""
                          $shadow: 'none',
                          $colors: (),
                          $font-families: (),
                        );
                        """);
        assertThat(values(new ValuesFile(path).read())).containsExactlyEntriesOf(written);

        // A value that could close the map never reaches the file.
        String before = Files.readString(path);
        written.put("space", "8px); @debug (1");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ValuesFile(path).write(written, List.of(), List.of()));
        written.put("space", "8px");
        written.put("font-text", "#{1}");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ValuesFile(path).write(written, List.of(), List.of()));
        written.put("font-text", "system-sans");
        written.put("color-brand", "#123456");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ValuesFile(path).write(written, List.of(), List.of()));
        assertThat(Files.readString(path)).isEqualTo(before);
    }

    @Test
    void theFingerprintIsThatOfTheBytes() throws IOException {
        assertThat(file().read().fingerprint()).isEqualTo("none");
        String written = file().write(DesignValues.defaults(), List.of(), List.of());
        assertThat(written).isEqualTo(file().read().fingerprint()).isNotEqualTo("none");

        // The same values, another file.
        String content = Files.readString(folder.resolve("_values.scss"));
        assertThat(read(content + "\n").fingerprint()).isNotEqualTo(written);
        assertThat(read("nonsense")).isInstanceOf(ValuesFile.Unreadable.class)
                .extracting(ValuesFile.Reading::fingerprint).isNotIn(written, "none");
        assertThat(read(content).fingerprint()).isEqualTo(written);
    }

    @Test
    void readsAnyOrderAndSpacing() throws IOException {
        Map<String, String> values = values(read("""
                /* merged by hand, with a ) and a ' in the comment */
                @forward "aquila/design/tokens" with($shadow:none,
                    $font-families: ('Inter': (('file': 'Inter/400.woff2', 'weight': '400', 'style': normal),)),
                  $font-text :
                      "Inter", // the body's font
                  $color-primary:    #000,
                )"""));

        assertThat(values).containsEntry("shadow", "none").containsEntry("font-text", "Inter")
                .containsEntry("color-primary", "#000").hasSize(29);
    }

    @Test
    void missingNameTakesTheDefault() throws IOException {
        Map<String, String> values = values(read("@forward 'aquila/design/tokens' with ($radius: 0px);\n"));

        assertThat(values).containsEntry("radius", "0px").containsEntry("space", "8px").hasSize(29);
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
    void aValueThatIsTooLongIsReportedNotRepeated() throws IOException {
        String content = "@forward 'aquila/design/tokens' with ($shadow: '0" + " ".repeat(600) + "0');";
        assertThat(unreadable(read(content)).problems())
                .containsExactly("$shadow is too long: at most 500 characters.");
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

    @Test
    void writesAndReadsASitesColours() throws IOException {
        List<NamedColour> colours = List.of(new NamedColour("accent", "#e07a1f"),
                new NamedColour("navy", "rgb(0, 0, 128)"));

        file().write(DesignValues.defaults(), colours, List.of());

        assertThat(Files.readString(folder.resolve("_values.scss")))
                .contains("\n  $colors: ('accent': #e07a1f, 'navy': rgb(0, 0, 128)),\n");
        assertThat(colours(file().read())).containsExactlyElementsOf(colours);

        // Neither a name nor a value that is not of its form reaches the file.
        String before = Files.readString(folder.resolve("_values.scss"));
        for (NamedColour refused : new NamedColour[] {new NamedColour("a': red, 'b", "red"),
                new NamedColour("primary", "red"), new NamedColour("accent", "red)); @debug (1"),
                new NamedColour("accent", null)}) {
            assertThatIllegalArgumentException().as(refused.toString())
                    .isThrownBy(() -> file().write(DesignValues.defaults(), List.of(refused), List.of()));
        }
        assertThat(Files.readString(folder.resolve("_values.scss"))).isEqualTo(before);
        assertThat(folder).isDirectoryNotContaining(path -> !path.getFileName().toString().equals("_values.scss"));
    }

    @Test
    void readsColoursWithUnquotedKeysAndAnySpacing() throws IOException {
        assertThat(colours(read("""
                @forward 'aquila/design/tokens' with ($colors:(accent:#E07A1F,
                    "brand-navy"  :
                      rgb( 0 0 128 / 50% )  , // the logo's
                  ));
                """))).containsExactly(new NamedColour("accent", "#E07A1F"),
                new NamedColour("brand-navy", "rgb( 0 0 128 / 50% )"));
        assertThat(colours(read("@forward 'aquila/design/tokens' with ($colors: ( ));\n"))).isEmpty();
        assertThat(colours(read("@forward 'aquila/design/tokens';\n"))).isEmpty();
    }

    @Test
    void aColoursMapItCannotReadIsReported() throws IOException {
        for (String map : new String[] {"map.merge((), ())", "('a': darken(#000, 5%))", "('a' red)", "(null: red)",
                "('a': '#fff')", "('a': red,, 'b': red)", "('primary': red)", "('a': red, a: blue)",
                "('A': red)", "('a': red) !default", "#{1}"}) {
            assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($colors: " + map + ");\n")).problems())
                    .as(map).singleElement().asString().contains("$colors");
        }
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($colors: ('a': darken(#000, 5%)));\n"))
                .problems()).singleElement().asString().contains("darken(#000, 5%)");
    }

    @Test
    void anEmptyOptionalValueHasNoLine() throws IOException {
        Map<String, String> values = DesignValues.defaults();
        values.put("font-size-h2", "2rem");
        values.remove("radius-large");

        file().write(values, List.of(), List.of());

        assertThat(Files.readString(folder.resolve("_values.scss")))
                .contains("  $font-size-h2: 2rem,\n")
                .doesNotContain("$radius-small", "$radius-large", "$font-size-h1");
    }

    @Test
    void readsNullForAnOptionalValue() throws IOException {
        assertThat(values(read("@forward 'aquila/design/tokens' with ($radius-small: null, $shadow: none);\n")))
                .containsEntry("radius-small", "").containsEntry("shadow", "none");
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($radius: null);\n")).problems())
                .hasSize(1);
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($radius-small: );\n")).problems())
                .hasSize(1);
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($shadow: soft);\n")).problems())
                .hasSize(1);
    }

    @Test
    void everyLineEndsInAComma() throws IOException {
        file().write(DesignValues.defaults(), List.of(new NamedColour("accent", "red")), List.of());

        List<String> lines = Files.readAllLines(folder.resolve("_values.scss"));

        assertThat(lines.subList(2, lines.size() - 1)).hasSize(23).allSatisfy(line -> assertThat(line).endsWith(","));
        assertThat(lines.getLast()).isEqualTo(");");
    }

    @Test
    void whatItWritesIsTheFixtureThatCompiles() throws IOException {
        Map<String, String> values = DesignValues.defaults();
        values.put("color-primary", "#2f5d8a");
        values.put("color-secondary", "rebeccapurple");
        values.put("color-text", "rgb(28 31 35)");
        values.put("color-background", "rgba(255, 255, 255, 0.9)");
        values.put("color-border", "hsl(214 12% 85%)");
        values.put("color-success", "hwb(123 18% 51%)");
        values.put("color-warning", "lab(52% 24 62)");
        values.put("color-error", "lch(40% 68 35)");
        values.put("radius-small", "3px");
        values.put("shadow", "0 1px 3px rgb(0 0 0 / 0.12), inset 0 0 0 1px #0000001a");
        values.put("font-text", "Inter");
        values.put("font-heading", "Source Serif 4");

        file().write(values, List.of(new NamedColour("accent", "oklab(0.68 0.11 0.12)"),
                new NamedColour("brand-navy", "oklch(25% 0.08 260deg)")), List.of(
                        family("Inter", new FontFace("400", "normal", "Inter/Inter-Regular.woff2"),
                                new FontFace("100 900", "italic", "Inter/InterVariable-Italic.woff2")),
                        family("Source Serif 4",
                                new FontFace("700", "normal", "Source Serif 4/SourceSerif4[1]-Bold.woff2"))));

        assertThat(Files.readAllBytes(folder.resolve("_values.scss")))
                .isEqualTo(Files.readAllBytes(Path.of("src", "test", "sass", "_written-values.scss")));
    }

    @Test
    void aDuplicatedNameIsReported() throws IOException {
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px, $space: 5px);\n"))
                .problems()).singleElement().asString().contains("$space", "more than once");
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($colors: (), $colors: ());\n"))
                .problems()).singleElement().asString().contains("$colors", "more than once");
    }

    @Test
    void readsCrLfLineEnds() throws IOException {
        ValuesFile.Reading reading = read("// a comment\r\n@forward 'aquila/design/tokens' with (\r\n"
                + "  $space: 4px,\r\n  $colors: ('accent': red),\r\n);\r\n");

        assertThat(values(reading)).containsEntry("space", "4px");
        assertThat(colours(reading)).containsExactly(new NamedColour("accent", "red"));
    }

    @Test
    void anEmptyEntryIsReported() throws IOException {
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px,, $radius: 2px);\n"))
                .problems()).singleElement().asString().contains("comma with nothing before it");
    }

    @Test
    void anUnterminatedStringIsReported() throws IOException {
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($font-text: 'Inter,\n);\n"))
                .problems()).singleElement().asString().contains("not closed");
    }

    @Test
    void anUnclosedMapStillReportsItsEntries() throws IOException {
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px * 2, $radius: 4px"))
                .problems()).hasSize(2)
                .anySatisfy(problem -> assertThat(problem).contains("$space"))
                .anySatisfy(problem -> assertThat(problem).contains("not closed"));
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($space: 4px);\n$gap: 2px;\n"))
                .problems()).singleElement().asString().endsWith("holds more: $gap: 2px;");
    }

    @Test
    void aQuotedBracketDoesNotEndTheFontFamilies() throws IOException {
        String content = "@forward 'aquila/design/tokens' with ($font-families: ('a)(': ()), $space: 4px);\n";

        assertThat(unreadable(read(content)).problems()).singleElement().asString().contains("$font-families", "'a)(': ()");
    }

    @Test
    void writesTheFamiliesTheFolderHolds() throws IOException {
        Files.createDirectories(folder.resolve("fonts/Inter"));
        Files.createDirectories(folder.resolve("fonts/Lora"));
        Files.writeString(folder.resolve("fonts/Inter/Inter-Regular.woff2"), "font");
        Files.writeString(folder.resolve("fonts/Inter/Inter-Bold.woff2"), "font");
        Files.writeString(folder.resolve("fonts/Lora/Lora.woff2"), "font");

        file().write(DesignValues.defaults(), List.of(), new FontFolder(folder.resolve("fonts")).families(Map.of()));

        // Lora has no file with a weight and a style, so it is not declared.
        assertThat(Files.readString(folder.resolve("_values.scss"))).contains("\n  $font-families: ('Inter': ("
                + "(weight: 700, style: normal, file: 'Inter/Inter-Bold.woff2'), "
                + "(weight: 400, style: normal, file: 'Inter/Inter-Regular.woff2'))),\n").doesNotContain("Lora");
    }

    @Test
    void refusesAFamilyOrAFaceThatCannotBeWritten() throws IOException {
        file().write(DesignValues.defaults(), List.of(), List.of());
        String before = Files.readString(folder.resolve("_values.scss"));
        FontFace face = new FontFace("400", "normal", "Inter/a.woff2");

        for (FontFamily refused : new FontFamily[] {
                family("a': (), 'b", new FontFace("400", "normal", "a': (), 'b/a.woff2")),
                family("system-sans", new FontFace("400", "normal", "system-sans/a.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/a'), @debug ('.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/#{1}.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/a\n.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/a?.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/a%20.woff2")),
                family("Inter", new FontFace("400", "normal", "Inter/../a.woff2")),
                family("Inter", new FontFace("400", "normal", "Lora/a.woff2")),
                family("Inter", new FontFace("400), @debug (1", "normal", "Inter/a.woff2")),
                family("Inter", new FontFace("450", "normal", "Inter/a.woff2")),
                family("Inter", new FontFace("400", "oblique", "Inter/a.woff2")),
                family("Inter", new FontFace(null, "normal", "Inter/a.woff2")),
                family("Inter", face, face)}) {
            assertThatIllegalArgumentException().as(refused.toString())
                    .isThrownBy(() -> file().write(DesignValues.defaults(), List.of(), List.of(refused)));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> file().write(DesignValues.defaults(), List.of(),
                List.of(family("Inter", face), family("Inter", new FontFace("700", "normal", "Inter/b.woff2")))));
        assertThat(Files.readString(folder.resolve("_values.scss"))).isEqualTo(before);
    }

    @Test
    void readsBackTheFacesItWrote() throws IOException {
        List<FontFace> faces = List.of(new FontFace("400", "normal", "Inter/a.woff2"),
                new FontFace("100 900", "italic", "Inter/Inter[wght] (1).woff2"),
                new FontFace("900", "normal", "Black Ops One/b.woff2"));

        file().write(DesignValues.defaults(), List.of(),
                List.of(family("Inter", faces.get(0), faces.get(1)), family("Black Ops One", faces.get(2))));

        assertThat(faces(file().read())).containsExactlyElementsOf(faces);
        // By hand: other spacing, quotes and order, and one face with no comma after it.
        assertThat(faces(read("""
                @forward 'aquila/design/tokens' with ($font-families:("Inter":((
                    file : "Inter/a.woff2" , style:'italic',
                    weight: 100   900, // the variable one
                  )),
                ));
                """))).containsExactly(new FontFace("100 900", "italic", "Inter/a.woff2"));
        assertThat(faces(read("@forward 'aquila/design/tokens' with ($font-families: ( ));\n"))).isEmpty();
        assertThat(faces(read("@forward 'aquila/design/tokens';\n"))).isEmpty();
    }

    @Test
    void aFontFamiliesMapItCannotReadIsReported() throws IOException {
        String face = "(weight: 400, style: normal, file: 'Inter/a.woff2')";
        for (String map : new String[] {
                "map.merge((), ())",
                "(Inter: (" + face + ",))",
                "('Inter': ())",
                "('Inter': " + face + ")",
                "('Inter': 'a.woff2')",
                "('Inter': (" + face + ",), 'Inter': ((weight: 700, style: normal, file: 'Inter/b.woff2'),))",
                "('Inter': (" + face + ", " + face + "))",
                "('Inter': (" + face + ",),, 'Lora': ())",
                "('Inter': ((weight: 400, style: normal),))",
                "('Inter': ((weight: 400, file: 'Inter/a.woff2'),))",
                "('Inter': ((weight: 400, style: normal, file: 'Inter/a.woff2', display: swap),))",
                "('Inter': ((weight: 400, weight: 400, file: 'Inter/a.woff2'),))",
                "('Inter': ((weight: bold, style: normal, file: 'Inter/a.woff2'),))",
                "('Inter': ((weight: 400, style: oblique, file: 'Inter/a.woff2'),))",
                "('Inter': ((weight: 400, style: normal, file: Inter),))",
                "('Inter': ((weight: 400, style: normal, file: 'Lora/a.woff2'),))",
                "('Inter': ((weight: 400, style: normal, file: 'Inter/sub/a.woff2'),))",
                "('Inter': ((weight: 400, style: normal, file: 'Inter/a.ttf'),))",
                "('Inter': (" + face + ",)) !default"}) {
            assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($font-families: " + map + ");\n"))
                    .problems()).as(map).singleElement().asString().contains("$font-families");
        }
        assertThat(unreadable(read("@forward 'aquila/design/tokens' with ($font-families: ('Inter': (mine(),)));\n"))
                .problems()).singleElement().asString().contains("'Inter': (mine(),)");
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

    private static List<NamedColour> colours(ValuesFile.Reading reading) {
        assertThat(reading).isInstanceOf(ValuesFile.Values.class);
        return ((ValuesFile.Values) reading).colours();
    }

    private static FontFamily family(String name, FontFace... faces) {
        return new FontFamily(name, Arrays.asList(faces), List.of(), List.of());
    }

    private static List<FontFace> faces(ValuesFile.Reading reading) {
        assertThat(reading).isInstanceOf(ValuesFile.Values.class);
        return ((ValuesFile.Values) reading).faces();
    }

    private static ValuesFile.Unreadable unreadable(ValuesFile.Reading reading) {
        assertThat(reading).isInstanceOf(ValuesFile.Unreadable.class);
        return (ValuesFile.Unreadable) reading;
    }
}
