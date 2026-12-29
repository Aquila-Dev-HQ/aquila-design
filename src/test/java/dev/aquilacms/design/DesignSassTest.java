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

    @Test
    void aSiteSetsWhatWasOnlyDerived() {
        assertThat(css("extended")).contains("--aq-color-accent: #e07a1f;", "--aq-color-accent-light:",
                "--aq-color-accent-dark:", "--aq-on-accent: #111111;", "--aq-color-brand-navy:",
                "--aq-on-brand-navy: #ffffff;", "--aq-color-tan:", "--aq-on-primary: #ffffff;",
                "--aq-on-background: #ffffff;", "--aq-radius-small: 3px;", "--aq-radius-large: 16px;",
                "--aq-font-size-h1: 3rem;", "--aq-font-size-h2: 31.25px;", "--aq-shadow: none;");
    }

    @Test
    void aSitesSassUsesTheFunctionsAndTheMixin() {
        assertThat(css("uses")).contains("color: #e07a1f", "border-color: #2f5d8a", "@media (min-width: 48rem)",
                "padding: 16px", "border-radius: 2px 4px 8px");
    }

    @Test
    void theColourFunctionsTakeAColor() {
        assertThat(css("uses")).contains("color: #111111", "border-color: #666666", "outline-color: rgb(70%");
    }

    @Test
    void aFontStackFallsBackToTheSansSerifUnlessToldOtherwise() {
        assertThat(css("uses")).contains("font-family: \"Inter\", system-ui", "font-family: \"Inter\", ui-monospace");
    }

    @Test
    void aSingleFaceNeedsNoCommaAfterIt() {
        String css = css("single-face");
        assertThat(css).contains("font-weight: 400;", "src: url(\"../fonts/Inter/400.woff2\") format(\"woff2\");");
        assertThat(css.split("@font-face", -1)).hasSize(2);
    }

    @Test
    void aSetRadiusWinsInTheFunction() {
        assertThat(css("radius-set")).contains("border-radius: 3px 16px");
    }

    @Test
    void theWrittenFileCompiles() {
        String css = css("written");
        assertThat(css).contains("--aq-color-brand-navy: oklch(", "--aq-font-text: \"Inter\", system-ui",
                // A family of two faces, then one of a single face.
                "src: url(\"../fonts/Inter/Inter-Regular.woff2\") format(\"woff2\");",
                "font-weight: 100 900;", "src: url(\"../fonts/Inter/InterVariable-Italic.woff2\")",
                "font-family: \"Source Serif 4\";", "src: url(\"../fonts/Source Serif 4/SourceSerif4[1]-Bold.woff2\")");
        assertThat(css.split("@font-face", -1)).hasSize(4);
    }

    private static String css(String name) {
        try {
            return Files.readString(Path.of("target", "test-css", name + ".css"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
