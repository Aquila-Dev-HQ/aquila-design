package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FontFolderTest {

    @TempDir
    Path folder;

    @Test
    void noFolderMeansNoFamilies() {
        assertThat(new FontFolder(folder.resolve("fonts")).families(Map.of())).isEmpty();
    }

    @Test
    void readsWeightsFromDownloadedNames() throws IOException {
        font("Lora/Lora-Regular.woff2");
        font("Inter/inter-v13-latin-700italic.woff2");
        font("Inter/Inter[wght].woff2");

        assertThat(families()).containsExactly(
                new FontFamily("Inter", List.of(
                        new FontFace("100 900", "normal", "Inter/Inter[wght].woff2"),
                        new FontFace("700", "italic", "Inter/inter-v13-latin-700italic.woff2")),
                        List.of(), List.of()),
                new FontFamily("Lora", List.of(new FontFace("400", "normal", "Lora/Lora-Regular.woff2")),
                        List.of(), List.of()));
    }

    @Test
    void aPlacedFileWinsOverItsName() throws IOException {
        font("Inter/Inter-Bold.woff2");
        font("Inter/brand.woff2");

        List<FontFamily> families = new FontFolder(folder).families(Map.of(
                "Inter/Inter-Bold.woff2", new FontFace("500", "italic", "Inter/Inter-Bold.woff2"),
                "Inter/brand.woff2", new FontFace("300", "normal", "Inter/brand.woff2")));

        assertThat(families).singleElement().satisfies(family -> {
            assertThat(family.faces()).containsExactly(
                    new FontFace("500", "italic", "Inter/Inter-Bold.woff2"),
                    new FontFace("300", "normal", "Inter/brand.woff2"));
            assertThat(family.unplaced()).isEmpty();
        });
    }

    @Test
    void aFileWithoutAWeightIsUnplaced() throws IOException {
        font("Inter/Inter.woff2");

        assertThat(families()).containsExactly(
                new FontFamily("Inter", List.of(), List.of("Inter/Inter.woff2"), List.of()));
    }

    @Test
    void twoFilesOfOneWeightAreReported() throws IOException {
        font("Inter/b-regular.woff2");
        font("Inter/a-400.woff2");

        assertThat(families()).singleElement().satisfies(family -> {
            assertThat(family.faces()).containsExactly(new FontFace("400", "normal", "Inter/a-400.woff2"));
            assertThat(family.unplaced()).containsExactly("Inter/b-regular.woff2");
            assertThat(family.problems()).singleElement().asString()
                    .contains("Inter/a-400.woff2", "Inter/b-regular.woff2", "400 normal");
        });
    }

    @Test
    void reportsAFileThatIsNotWoff2() throws IOException {
        font("Inter/Inter-Regular.ttf");
        font("Inter/static/Inter-Bold.woff2");

        assertThat(families()).singleElement().satisfies(family -> {
            assertThat(family.faces()).isEmpty();
            assertThat(family.unplaced()).isEmpty();
            assertThat(family.problems()).hasSize(2)
                    .anySatisfy(problem -> assertThat(problem).contains("Inter/Inter-Regular.ttf"))
                    .anySatisfy(problem -> assertThat(problem).contains("Inter/static"));
        });
    }

    @Test
    void refusesAFileNameThatCouldCloseTheString() throws IOException {
        for (String name : new String[] {"a'-400.woff2", "a\"-400.woff2", "a\\-400.woff2", "a#-400.woff2",
                "a{-400.woff2", "a}-400.woff2", "a\n-400.woff2", "a\u0007-400.woff2", "a\u2028-400.woff2"}) {
            font("Inter/" + name);
        }

        assertThat(families()).singleElement().satisfies(family -> {
            assertThat(family.faces()).isEmpty();
            assertThat(family.unplaced()).isEmpty();
            assertThat(family.problems()).hasSize(9).allSatisfy(problem -> assertThat(problem)
                    .contains("Inter/a?-400.woff2").doesNotContain("'", "\"", "\\", "#", "{", "}", "\n"));
        });
    }

    @Test
    void refusesAFolderNameWithAQuote() throws IOException {
        font("Bob's Hand/Regular.woff2");
        font("under_score/Regular.woff2");

        assertThat(families()).hasSize(2).allSatisfy(family -> {
            assertThat(family.faces()).isEmpty();
            assertThat(family.unplaced()).isEmpty();
            assertThat(family.problems()).hasSize(1);
        });
        assertThat(families().getFirst().problems().getFirst()).contains("Bob?s Hand").doesNotContain("'");
    }

    @Test
    void refusesAFolderNamedAsABuiltInFont() throws IOException {
        for (String name : new String[] {"system-sans", "system-serif", "system-mono"}) {
            font(name + "/Regular.woff2");
        }

        assertThat(families()).hasSize(3).allSatisfy(family -> {
            assertThat(family.faces()).isEmpty();
            assertThat(family.problems()).singleElement().asString().contains(family.name(), "built-in");
        });
    }

    @Test
    void aPlacementForAMissingFileIsIgnored() throws IOException {
        font("Inter/Inter-Regular.woff2");

        List<FontFamily> families = new FontFolder(folder).families(Map.of(
                "Inter/gone.woff2", new FontFace("400", "normal", "Inter/gone.woff2"),
                "Lora/gone.woff2", new FontFace("400", "normal", "Lora/gone.woff2")));

        assertThat(families).containsExactly(new FontFamily("Inter",
                List.of(new FontFace("400", "normal", "Inter/Inter-Regular.woff2")), List.of(), List.of()));
    }

    @Test
    void aLinkIsNotFollowed(@TempDir Path outside) throws IOException {
        Path secret = Files.writeString(outside.resolve("Bold.woff2"), "font");
        font("Inter/Inter-Regular.woff2");
        Files.createSymbolicLink(folder.resolve("Inter/Bold.woff2"), secret);
        Files.createSymbolicLink(folder.resolve("Elsewhere"), outside);

        assertThat(families()).hasSize(2).satisfiesExactly(
                linked -> {
                    assertThat(linked.faces()).isEmpty();
                    assertThat(linked.problems()).singleElement().asString().contains("Elsewhere", "link");
                },
                inter -> {
                    assertThat(inter.faces())
                            .containsExactly(new FontFace("400", "normal", "Inter/Inter-Regular.woff2"));
                    assertThat(inter.problems()).singleElement().asString().contains("Inter/Bold.woff2", "link");
                });
    }

    private List<FontFamily> families() {
        return new FontFolder(folder).families(Map.of());
    }

    private void font(String file) throws IOException {
        Path path = folder.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "font");
    }
}
