package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DesignValuesTest {

    private static final Set<String> FONTS = Set.of("system-sans", "system-serif", "system-mono");

    @Test
    void theDefaultsAreValid() {
        assertThat(DesignValues.DEFINITIONS).hasSize(29);
        assertThat(DesignValues.validate(DesignValues.defaults(), FONTS)).isEmpty();
    }

    @Test
    void defaultsEqualTheSassDefaults() throws IOException {
        String tokens;
        try (InputStream in = getClass().getResourceAsStream("/META-INF/aquila-sass/aquila/design/_tokens.scss")) {
            tokens = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Map<String, String> sass = new LinkedHashMap<>();
        Matcher line = Pattern.compile("(?m)^\\$([a-z0-9-]+): (.+) !default;$").matcher(tokens);
        while (line.find()) {
            // null marks a value that is only derived; quotes are Sass's way of writing a text.
            sass.put(line.group(1), line.group(2).equals("null") ? "" : line.group(2).replace("'", ""));
        }
        sass.remove("colors");
        sass.remove("font-families");

        assertThat(DesignValues.defaults()).containsExactlyEntriesOf(sass);
    }

    @Test
    void acceptsAColourName() {
        assertThat(ColourForm.NAMES).hasSize(148);
        ColourForm.NAMES.forEach(name -> assertThat(problemsWith("color-primary", name)).as(name).isEmpty());
    }

    @Test
    void refusesAnUnknownColourName() {
        for (String value : new String[] {"reddish", "Red", "transparent", "currentcolor", "#12", "#12345",
                "#1234567", "#fff); @import 'x'; (", "#fff\n", " red", ""}) {
            assertThat(problemsWith("color-primary", value)).as(value).containsOnlyKeys("color-primary");
        }
        assertThat(problemsWith("color-primary", "#ABC")).isEmpty();
    }

    @Test
    void acceptsEveryColourForm() {
        for (String value : new String[] {"#abcd", "#2f5d8acc", "rgb(47 93 138)", "rgb(47, 93, 138)",
                "rgba(47, 93, 138, 0.5)", "hsl(210 50% 36% / 0.5)", "hwb(210 18% 46%)", "lab(38% -3 -30)",
                "lch(38% 30 264)", "oklab(0.46 -0.03 -0.09)", "oklch(46% 0.09 250deg)"}) {
            assertThat(problemsWith("color-primary", value)).as(value).isEmpty();
        }
    }

    @Test
    void refusesAColourThatIsAnExpression() {
        for (String value : new String[] {"color-mix(in srgb, red, blue)", "var(--x)", "rgb(0 0 0 / calc(1))",
                "rgb(from red r g b)", "rgb(0 0 0); x", "rgb(0 0 0)) ; @import 'x'; (", "hsl(0 0% 0%",
                "rgb(0 0 none)", "rgb(0 0)", "rgb(0 0 0 0)", "rgb(0, 0 0)", "lab(1, 2, 3)", "rgb(0 0 0)\n",
                "rgb(0\n0 0)"}) {
            assertThat(problemsWith("color-primary", value)).as(value).containsOnlyKeys("color-primary");
        }
    }

    @Test
    void refusesAColourThatSassWouldNotCompile() {
        for (String value : new String[] {"rgb(10 +20 30)", "lab(50% +10 20)", "hsl(210, 50, 36)",
                "rgb(47deg 93 138)", "hsl(50% 50% 50%)", "oklch(50% 0.1 50%)", "oklab(0.5 10deg 0)",
                "rgb(10 20 30 / 1turn)", "hsl(210 50 36%)", "hwb(210 18% 46)", "hwb(210, 18%, 46%)",
                "lch(38%, 30, 264)", "rgb(+1 2 3)"}) {
            assertThat(problemsWith("color-primary", value)).as(value).containsOnlyKeys("color-primary");
        }
        // Sass does not look inside the shadow's string, so a colour there has to be refused here.
        assertThat(problemsWith("shadow", "0 1px 2px rgb(47deg 1 1)")).containsOnlyKeys("shadow");
    }

    @Test
    void anOptionalValueMayBeEmpty() {
        List<ValueDefinition> optional = DesignValues.DEFINITIONS.stream().filter(ValueDefinition::optional).toList();
        assertThat(optional).extracting(ValueDefinition::name).containsExactly("radius-small", "radius-large",
                "font-size-h1", "font-size-h2", "font-size-h3", "font-size-h4", "font-size-h5", "font-size-h6");
        assertThat(optional).extracting(ValueDefinition::defaultValue).containsOnly("");
        Map<String, String> values = DesignValues.defaults();
        optional.forEach(definition -> values.remove(definition.name()));
        assertThat(DesignValues.validate(values, FONTS)).isEmpty();
        assertThat(problemsWith("radius-small", "3px")).isEmpty();
        assertThat(problemsWith("radius-small", "3")).containsOnlyKeys("radius-small");
        assertThat(problemsWith("radius", "")).containsOnlyKeys("radius");
    }

    @Test
    void acceptsAShadowOfTwoLayers() {
        for (String value : new String[] {"none", "0 1px 3px rgb(0 0 0 / 0.12), 0 4px 8px -2px #0003",
                "inset 0 0 0 1px red", "rgba(0, 0, 0, 0.5) 0 1px,0 0 .5rem 2em inset"}) {
            assertThat(problemsWith("shadow", value)).as(value).isEmpty();
        }
    }

    @Test
    void refusesAShadowThatCouldCloseTheString() {
        for (String value : new String[] {"0 0 1px red'", "0 0 1px \"red\"", "0 0 1px \\", "0 0 1px; x",
                "0 0 #{1}px", "0 0 1px\n", "0 0 1px rgb(0 0 0)) x", "soft", "", "0", "0 0 0 0 0", "0 0 red blue",
                "0 red 0", "inset 0 0 inset", "none, 0 0", "0 0,", "0 0, ", "0 0, 0 0, 0 0, 0 0, 0 0", "0 0 1%",
                "0 0 var(--x)"}) {
            assertThat(problemsWith("shadow", value)).as(value).containsOnlyKeys("shadow");
        }
    }

    @Test
    void validatesASitesColours() {
        assertThat(DesignValues.validateColours(List.of(new NamedColour("accent", "#e07a1f"),
                new NamedColour("brand-2", "oklch(25% 0.08 260)")))).isEmpty();
        assertThat(DesignValues.validateColours(List.of(
                new NamedColour("primary", "#000"),
                new NamedColour("accent-light", "#000"),
                new NamedColour("accent-dark", "#000"),
                new NamedColour("tan", "tan"),
                new NamedColour("tan", "#000"),
                new NamedColour("Accent", "#000"),
                new NamedColour("a'b", "#000"),
                new NamedColour("a".repeat(41), "#000"),
                new NamedColour("good", "darken(#000, 5%)"),
                new NamedColour(null, null))))
                .containsOnlyKeys("colors[0].name", "colors[1].name", "colors[2].name", "colors[4].name",
                        "colors[5].name", "colors[6].name", "colors[7].name", "colors[8].value", "colors[9].name",
                        "colors[9].value");
    }

    @Test
    void refusesALengthWithoutAUnit() {
        assertThat(problemsWith("space", "8")).containsOnlyKeys("space");
        assertThat(problemsWith("space", "-8px")).containsOnlyKeys("space");
        assertThat(problemsWith("space", "8em")).containsOnlyKeys("space");
        assertThat(problemsWith("space", "0.5rem")).isEmpty();
        assertThat(problemsWith("heading-scale", "0.9")).containsOnlyKeys("heading-scale");
        assertThat(problemsWith("heading-scale", "2.01")).containsOnlyKeys("heading-scale");
        assertThat(problemsWith("heading-scale", "2")).isEmpty();
        assertThat(problemsWith("shadow", "huge")).containsOnlyKeys("shadow");
    }

    @Test
    void refusesBreakpointsOutOfOrder() {
        assertThat(problemsWith("breakpoint-medium", "30rem")).containsOnlyKeys("breakpoint-medium");
        assertThat(problemsWith("breakpoint-medium", "36rem")).containsOnlyKeys("breakpoint-medium");
        assertThat(problemsWith("breakpoint-medium", "768px")).containsOnlyKeys("breakpoint-medium");
    }

    @Test
    void refusesAFontThatIsNotOffered() {
        assertThat(problemsWith("font-text", "Inter")).containsOnlyKeys("font-text");
        Map<String, String> values = DesignValues.defaults();
        values.put("font-text", "Inter");
        assertThat(DesignValues.validate(values, Set.of("Inter", "system-sans", "system-mono"))).isEmpty();
        // Offered, but it would end the quoted string it is written into.
        values.put("font-text", "a'b");
        assertThat(DesignValues.validate(values, Set.of("a'b", "system-sans", "system-mono")))
                .containsOnlyKeys("font-text");
    }

    @Test
    void refusesAnUnknownName() {
        assertThat(problemsWith("color-brand", "#123456")).containsOnlyKeys("color-brand");
        Map<String, String> values = DesignValues.defaults();
        values.remove("radius");
        assertThat(DesignValues.validate(values, FONTS)).containsOnlyKeys("radius");
    }

    /** The admin screen's tests read the same file, so that the preview takes what a save takes. */
    @Test
    void takesAndRefusesTheSamplesThatThePreviewDoes() throws IOException {
        JsonNode samples;
        try (InputStream in = getClass().getResourceAsStream("/value-samples.json")) {
            samples = JsonMapper.builder().build().readTree(in);
        }
        assertThat(texts(samples.get("names"))).containsExactlyInAnyOrderElementsOf(ColourForm.NAMES);
        for (Map.Entry<String, String> group : Map.of("colours", "color-primary", "shadows", "shadow").entrySet()) {
            JsonNode both = samples.get(group.getKey());
            for (String value : texts(both.get("accepted"))) {
                assertThat(problemsWith(group.getValue(), value)).as(value).isEmpty();
            }
            for (String value : texts(both.get("refused"))) {
                assertThat(problemsWith(group.getValue(), value)).as(value).containsOnlyKeys(group.getValue());
            }
        }
    }

    private static List<String> texts(JsonNode array) {
        return array.valueStream().map(JsonNode::asString).toList();
    }

    @Test
    void refusesAValueThatIsTooLong() {
        String message = "is too long: at most 500 characters";
        String zeros = "0".repeat(500);
        // Each but the name would be right if it were shorter.
        Map.of("color-primary", "rgb(1 2 3" + " ".repeat(500) + ")", "space", zeros + "8px", "radius-small",
                zeros + "8px", "heading-scale", "1." + zeros, "shadow", "0" + " ".repeat(500) + "0")
                .forEach((name, value) ->
                        assertThat(problemsWith(name, value)).as(name).containsExactly(Map.entry(name, message)));
        Map<String, String> fonts = DesignValues.defaults();
        fonts.put("font-text", "a".repeat(501));
        assertThat(DesignValues.validate(fonts, Set.of("a".repeat(501), "system-sans", "system-mono")))
                .containsExactly(Map.entry("font-text", message));
        assertThat(DesignValues.validateColours(List.of(
                new NamedColour("a".repeat(501), "rgb(1 2 3" + " ".repeat(500) + ")"))))
                .containsExactly(Map.entry("colors[0].name", message), Map.entry("colors[0].value", message));

        assertThat(problemsWith("space", "0".repeat(497) + "8px")).isEmpty();
    }

    @Test
    void refusesAVeryLongValueAtOnce() {
        assertTimeoutPreemptively(Duration.ofMillis(500), () -> {
            for (int i = 0; i < 5; i++) {
                assertThat(problemsWith("shadow", " ".repeat(100_000))).containsOnlyKeys("shadow");
            }
        });
    }

    private static Map<String, String> problemsWith(String name, String value) {
        Map<String, String> values = DesignValues.defaults();
        values.put(name, value);
        return DesignValues.validate(values, FONTS);
    }
}
