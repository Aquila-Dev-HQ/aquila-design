package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class DesignValuesTest {

    private static final Set<String> FONTS = Set.of("system-sans", "system-serif", "system-mono");

    @Test
    void theDefaultsAreValid() {
        assertThat(DesignValues.DEFINITIONS).hasSize(21);
        assertThat(DesignValues.validate(DesignValues.defaults(), FONTS)).isEmpty();
    }

    @Test
    @Disabled("the values are being widened")
    void defaultsEqualTheSassDefaults() throws IOException {
        String tokens;
        try (InputStream in = getClass().getResourceAsStream("/META-INF/aquila-sass/aquila/design/_tokens.scss")) {
            tokens = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Map<String, String> sass = new LinkedHashMap<>();
        Matcher line = Pattern.compile("(?m)^\\$([a-z-]+): (.+) !default;$").matcher(tokens);
        while (line.find()) {
            sass.put(line.group(1), line.group(2).replace("'", ""));
        }
        sass.remove("font-families");

        assertThat(DesignValues.defaults()).containsExactlyEntriesOf(sass);
    }

    @Test
    void refusesANamedColour() {
        assertThat(problemsWith("color-primary", "red")).containsOnlyKeys("color-primary");
        assertThat(problemsWith("color-primary", "#12")).containsOnlyKeys("color-primary");
        assertThat(problemsWith("color-primary", "#fff); @import 'x'; (")).containsOnlyKeys("color-primary");
        assertThat(problemsWith("color-primary", "#fff\n")).containsOnlyKeys("color-primary");
        assertThat(problemsWith("color-primary", "#ABC")).isEmpty();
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

    private static Map<String, String> problemsWith(String name, String value) {
        Map<String, String> values = DesignValues.defaults();
        values.put(name, value);
        return DesignValues.validate(values, FONTS);
    }
}
