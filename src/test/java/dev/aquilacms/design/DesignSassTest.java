package dev.aquilacms.design;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Reads the CSS that the build compiled from the entry files in src/test/sass. */
class DesignSassTest {

    @Test
    void defaultsBecomeCustomProperties() {
        assertThat(css("defaults")).contains("--aq-color-primary: #2f5d8a;", "--aq-space-4: 32px;",
                "--aq-radius-small: 2px;", "--aq-radius-large: 8px;", "--aq-font-size-h4: 20px;",
                "--aq-on-primary: #ffffff;", "--aq-on-background: #111111;",
                "--aq-shadow: 0 1px 3px rgb(0 0 0 / 0.12);");
    }

    @Test
    void aSitesValuesReachWhatIsDerived() {
        assertThat(css("configured")).contains("--aq-color-primary: #b3261e;", "--aq-space-4: 24px;",
                "--aq-radius-large: 24px;", "--aq-shadow: 0 4px 12px rgb(0 0 0 / 0.2);")
                .doesNotContain("#2f5d8a");
    }

    @Test
    void tokensAloneEmitNoCss() {
        assertThat(css("tokens-only")).isBlank();
    }

    @Test
    void onlyTheFamiliesInUseAreLoaded() {
        String css = css("fonts");
        assertThat(css).contains("--aq-font-text: \"Inter\", system-ui",
                "src: url(\"../fonts/Inter/400.woff2\") format(\"woff2\");",
                "font-style: italic;", "font-display: swap;").doesNotContain("Lora");
        assertThat(css.split("@font-face", -1)).hasSize(3);
    }

    @Test
    void textAndHeadingsHaveBaseStyles() {
        assertThat(css("defaults")).contains("body {", "h1 {").doesNotContain("@font-face");
    }

    private static String css(String name) {
        try {
            return Files.readString(Path.of("target", "test-css", name + ".css"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
