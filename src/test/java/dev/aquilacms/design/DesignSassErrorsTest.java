package dev.aquilacms.design;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What a site's build says when its Sass uses the design system wrongly. An entry file that must not compile would stop
 * this module's own build, so these run the compiler themselves: the one that the build unpacked to compile the entry
 * files in src/test/sass.
 */
class DesignSassErrorsTest {

    private static final Path COMPILERS =
            Path.of(System.getProperty("java.io.tmpdir"), "dart-sass-maven-plugin");
    private static final String TOKENS = "@use 'aquila/design/tokens' as d";

    @ParameterizedTest
    @ValueSource(strings = {"primary-light", "accent-dark"})
    void aSitesColourNamedLikeAShade(String name) throws Exception {
        assertThat(error(TOKENS + " with ($colors: ('" + name + "': red));")).isEqualTo("The colour '" + name
                + "' must not end in -light or -dark, which name a colour's shades. Choose another name.");
    }

    @Test
    void aSitesColourNamedAsABuiltIn() throws Exception {
        assertThat(error(TOKENS + " with ($colors: ('primary': red));"))
                .isEqualTo("The colour 'primary' is built in. Set $color-primary, or choose another name.");
    }

    @Test
    void aFontThatIsNotDeclared() throws Exception {
        assertThat(error("@use 'aquila/design' with ($font-text: 'Inter');")).isEqualTo(
                "The font 'Inter' is chosen but not declared. In src/main/sass/_values.scss, set it back to a built-in"
                        + " one, such as 'system-sans'. Saving in the Design screen declares the files in"
                        + " src/main/resources/static/fonts/Inter/; choose the font there.");
    }

    @Test
    void aFallbackThatDoesNotExist() throws Exception {
        String message = "There is no fallback 'Arial'. The fallbacks are: system-sans, system-serif, system-mono.";
        assertThat(error(TOKENS + " with ($font-families: ('Inter': ()));"
                + "a { font-family: d.font-stack('Inter', 'Arial') }")).isEqualTo(message);
        assertThat(error(TOKENS + "; a { font-family: d.font-stack('system-sans', 'Arial') }")).isEqualTo(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "7", "-1", "1.5", "h1"})
    void aHeadingLevelThatDoesNotExist(String level) throws Exception {
        assertThat(error(TOKENS + "; a { font-size: d.heading-size(" + level + ") }"))
                .isEqualTo("There is no heading level '" + level + "'. The levels are: 1, 2, 3, 4, 5, 6.");
    }

    /** The message of the {@code @error} that compiling this text stops at. */
    private static String error(String sass) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(compiler().toString(), "--stdin", "--no-unicode",
                "--load-path=src/main/resources/META-INF/aquila-sass").redirectErrorStream(true).start();
        try (var in = process.getOutputStream()) {
            in.write(sass.getBytes(StandardCharsets.UTF_8));
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor()).as(output).isNotZero();
        // Sass prints the text as a Sass string, in whichever quotes it does not hold.
        String first = output.lines().findFirst().orElseThrow();
        assertThat(first).matches("Error: \".*\"");
        return first.substring("Error: \"".length(), first.length() - 1);
    }

    private static Path compiler() throws IOException {
        try (Stream<Path> files = Files.walk(COMPILERS)) {
            List<Path> found = files.filter(file -> file.endsWith("2.3.0/sass")).toList();
            assertThat(found).as("the compiler that the build unpacked in " + COMPILERS).isNotEmpty();
            return found.getFirst();
        }
    }
}
