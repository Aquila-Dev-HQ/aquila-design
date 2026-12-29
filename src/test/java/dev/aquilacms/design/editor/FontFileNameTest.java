package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class FontFileNameTest {

    @Test
    void aVariableFontHoldsEveryWeight() {
        for (String name : new String[] {"Inter-Variable", "Inter[wght]", "Inter-wght", "Inter-VF", "InterVF",
                "inter_vf_latin", "InterVariable"}) {
            assertFace("Inter", name, "100 900", "normal");
        }
        // "vf" inside a longer word says nothing.
        assertThat(FontFileName.read("Inter", "Inter-vfx.woff2")).isEmpty();
    }

    @Test
    void eachWeightWordHasItsWeight() {
        String[][] words = {{"Thin", "100"}, {"Hairline", "100"}, {"ExtraLight", "200"}, {"UltraLight", "200"},
                {"Light", "300"}, {"Regular", "400"}, {"Normal", "400"}, {"Medium", "500"}, {"SemiBold", "600"},
                {"DemiBold", "600"}, {"Bold", "700"}, {"ExtraBold", "800"}, {"UltraBold", "800"}, {"Black", "900"},
                {"Heavy", "900"}};
        for (String[] word : words) {
            assertFace("Inter", "Inter-" + word[0], word[1], "normal");
        }
    }

    @Test
    void aCompoundWeightWordMayBeSplit() {
        for (String separator : new String[] {" ", "-", "_"}) {
            assertFace("Inter", "Inter-Extra" + separator + "Light", "200", "normal");
            assertFace("Inter", "Inter-ultra" + separator + "light", "200", "normal");
            assertFace("Inter", "Inter-Semi" + separator + "Bold", "600", "normal");
            assertFace("Inter", "Inter-demi" + separator + "bold", "600", "normal");
            assertFace("Inter", "Inter-Extra" + separator + "Bold", "800", "normal");
            assertFace("Inter", "Inter-ULTRA" + separator + "BOLD", "800", "normal");
        }
    }

    @Test
    void aNumberInHundredsIsAWeight() {
        for (int weight = 100; weight <= 900; weight += 100) {
            assertFace("Inter", "inter-v13-latin-" + weight, Integer.toString(weight), "normal");
        }
        // The last weight named wins, here a word after a number.
        assertFace("Inter", "Inter-700-Light", "300", "normal");
        for (String name : new String[] {"Inter-1000", "Inter-2700", "Inter-000", "Inter-450", "inter-v13"}) {
            assertThat(FontFileName.read("Inter", name + ".woff2")).as(name).isEmpty();
        }
    }

    @Test
    void italicIsReadFromTheName() {
        assertFace("Inter", "Inter-Italic", "400", "italic");
        assertFace("Inter", "Inter-Ital", "400", "italic");
        assertFace("Inter", "Inter-BoldItalic", "700", "italic");
        assertFace("Inter", "inter-v13-latin-700italic", "700", "italic");
        assertFace("Inter", "InterVariable-Italic", "100 900", "italic");
        assertFace("Inter", "Inter[wght]", "100 900", "normal");
        assertFace("Black Ops One", "BlackOpsOne-Regular", "400", "normal");
    }

    @Test
    void aNameWithoutWeightOrItalicSaysNothing() {
        assertThat(FontFileName.read("Inter", "Inter.woff2")).isEmpty();
        assertThat(FontFileName.read("Inter", "brand-font.woff2")).isEmpty();
    }

    @Test
    void theFamilysOwnNameIsNotAWeight() {
        assertThat(FontFileName.read("Black Ops One", "BlackOpsOne.woff2")).isEmpty();
        assertThat(FontFileName.read("Black Ops One", "black_ops-one.woff2")).isEmpty();
        assertFace("Archivo Black", "archivo-black-italic", "400", "italic");
        assertFace("Work-Sans Thin", "WorkSansThin-Bold", "700", "normal");
        // A name that does not begin with the family's is read whole.
        assertFace("Inter", "Black-Inter", "900", "normal");
    }

    @Test
    void theExtensionAndTheCaseDoNotMatter() {
        assertThat(FontFileName.read("Inter", "INTER-BOLDITALIC.WOFF2"))
                .contains(new FontFace("700", "italic", "Inter/INTER-BOLDITALIC.WOFF2"));
    }

    @Test
    void aWeightWordInsideAnotherWordSaysNothing() {
        assertFace("Brand", "Blackadder-Bold", "700", "normal");
        assertFace("Brand", "Lighthouse-Bold", "700", "normal");
        assertFace("Brand", "Normalidad-Bold", "700", "normal");
        assertThat(FontFileName.read("Brand", "Boldonse.woff2")).isEmpty();
    }

    @Test
    void theLastWeightWordWins() {
        assertFace("Brand", "BlackOpsOne-Regular", "400", "normal");
        assertFace("Brand", "Brand-Light-700", "700", "normal");
        // A variable font holds every weight, whatever else its name says.
        assertFace("Brand", "Brand-Variable-Bold", "100 900", "normal");
    }

    @Test
    void italInsideAnotherWordIsNotItalic() {
        assertFace("Brand", "Digital-Regular", "400", "normal");
        assertThat(FontFileName.read("Brand", "Capital.woff2")).isEmpty();
    }

    @Test
    void aNumberAfterVIsAVersion() {
        assertThat(FontFileName.read("Brand", "font-v300-latin.woff2")).isEmpty();
        // Nor is a size a weight.
        assertFace("Brand", "Inter_18pt-Bold", "700", "normal");
    }

    @Test
    void wordsRunTogetherAreRead() {
        assertFace("Brand", "inter-semibolditalic", "600", "italic");
        assertFace("Brand", "Inter-Extra-Light", "200", "normal");
        assertFace("Brand", "Inter-Semi-bolditalic", "600", "italic");
    }

    @Test
    void aDownloadedVariableFontNameIsRead() {
        assertFace("Brand", "Inter-Italic-VariableFont_opsz,wght", "100 900", "italic");
        assertFace("Brand", "InterVF", "100 900", "normal");
    }

    @Test
    void normalIsAStyleWhenAWeightIsNamed() {
        assertFace("Brand", "roboto-latin-500-normal", "500", "normal");
        assertFace("Brand", "roboto-latin-ext-700-normal", "700", "normal");
        assertFace("Brand", "roboto-latin-400-normal", "400", "normal");
        assertFace("Brand", "Inter-Normal", "400", "normal");
        assertFace("Brand", "roboto-latin-500-italic", "500", "italic");
    }

    @Test
    void itAfterAWeightIsItalic() {
        assertFace("Brand", "SourceSans3-BoldIt", "700", "italic");
        assertFace("Brand", "SourceSans3-SemiboldIt", "600", "italic");
        assertFace("Brand", "SourceSans3-ExtraLightIt", "200", "italic");
        assertThat(FontFileName.read("Brand", "SourceSans3-It.woff2")).isEmpty();
        assertFace("Brand", "Brand-Itself-Bold", "700", "normal");
    }

    private static void assertFace(String family, String name, String weight, String style) {
        String file = name + ".woff2";
        assertThat(FontFileName.read(family, file)).as(file)
                .isEqualTo(Optional.of(new FontFace(weight, style, family + "/" + file)));
    }
}
