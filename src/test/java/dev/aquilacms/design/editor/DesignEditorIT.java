package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.example.designapp.DesignApp;
import dev.aquilacms.design.AdminSession;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** The Design screen's two endpoints, on a started site whose source folder is a temporary one. */
@SpringBootTest(classes = DesignApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:h2:mem:design;DB_CLOSE_DELAY=-1",
                "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.open-in-view=false",
                "spring.flyway.enabled=false",
                "aquila.cms.admin.password-hash={bcrypt}$2a$10$N4OfTSUU.uJ07WHd1e.gHeRnIcj8vtdVVyXOt73eS8UEe8JER5uFa",
                "aquila.cms.media.storage-path=target/test-media", "aquila.design.editor.enabled=true"})
class DesignEditorIT {

    private static final String DESIGN = "/cms/api/admin/design";
    private static final String MARKER = "compiled.marker";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    static Path site;

    @LocalServerPort
    int port;

    private AdminSession admin;

    @DynamicPropertySource
    static void siteDirectory(DynamicPropertyRegistry registry) {
        registry.add("aquila.design.editor.site-directory", () -> {
            try {
                SiteSourceTest.sourceTree(site);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            return site.toString();
        });
    }

    @BeforeEach
    void freshSite() throws Exception {
        delete(site.resolve("src/main/sass/_values.scss"));
        delete(site.resolve("src/main/resources"));
        delete(site.resolve(MARKER));
        delete(site.resolve("building"));
        delete(site.resolve("builds"));
        wrapper("echo built > " + MARKER);
        admin = AdminSession.login(baseUrl());
    }

    @Test
    void needsALogin() throws Exception {
        HttpClient anonymous = HttpClient.newHttpClient();

        HttpResponse<String> response = anonymous.send(HttpRequest.newBuilder(URI.create(baseUrl() + DESIGN)).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void needsTheCsrfToken() throws Exception {
        CookieManager cookies = new CookieManager();
        HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
        client.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/cms/api/admin/config")).build(),
                HttpResponse.BodyHandlers.ofString());
        String token = cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("CMS-XSRF-TOKEN"))
                .findFirst().orElseThrow().getValue();
        HttpResponse<String> login = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl() + "/cms/api/admin/login"))
                        .header("Content-Type", "application/json").header("X-CMS-XSRF-TOKEN", token)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"admin\",\"password\":\"secret\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(client.send(HttpRequest.newBuilder(URI.create(baseUrl() + DESIGN)).build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);

        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl() + DESIGN)).header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(body(defaults()))).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(valuesFile()).doesNotExist();
    }

    @Test
    void readsTheDefaultsWhenThereIsNoFile() throws Exception {
        JsonNode design = get();

        assertThat(design.propertyNames()).containsExactlyInAnyOrder("readable", "problems", "content", "file",
                "fingerprint", "values", "colors", "definitions", "fonts", "fontProblems", "fontsChanged");
        assertThat(design.get("readable").asBoolean()).isTrue();
        assertThat(design.get("problems").isEmpty()).isTrue();
        assertThat(design.get("content").isNull()).isTrue();
        assertThat(design.get("file").asString()).isEqualTo("src/main/sass/_values.scss");
        assertThat(design.get("values").get("color-primary").asString()).isEqualTo("#2f5d8a");
        assertThat(design.get("values").get("radius-small").asString()).isEmpty();
        assertThat(design.get("values").size()).isEqualTo(DesignValues.DEFINITIONS.size());
        assertThat(design.get("colors").isArray()).isTrue();
        assertThat(design.get("colors").isEmpty()).isTrue();
        assertThat(design.get("definitions").size()).isEqualTo(DesignValues.DEFINITIONS.size());
        assertThat(design.get("definitions").get(0)).isEqualTo(JSON.readTree("""
                {"name": "color-primary", "group": "colors", "label": "Primary", "kind": "color",
                 "defaultValue": "#2f5d8a", "optional": false}"""));
        assertThat(design.get("definitions").valueStream().map(definition -> definition.get("kind").asString())
                .distinct()).containsExactlyInAnyOrder("color", "length", "number", "font", "shadow");
        assertThat(design.get("fonts")).isEqualTo(JSON.readTree("""
                [{"key": "system-sans", "label": "System sans-serif", "builtIn": true, "faces": [], "unplaced": [],
                  "problems": [], "clashed": []},
                 {"key": "system-serif", "label": "System serif", "builtIn": true, "faces": [], "unplaced": [],
                  "problems": [], "clashed": []},
                 {"key": "system-mono", "label": "System monospace", "builtIn": true, "faces": [], "unplaced": [],
                  "problems": [], "clashed": []}]"""));
        assertThat(design.get("fontProblems").isEmpty()).isTrue();
    }

    @Test
    void savesAndCompiles() throws Exception {
        ObjectNode values = defaults();
        values.put("color-primary", "#112233");

        HttpResponse<String> response = admin.put(DESIGN, body(values));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode result = JSON.readTree(response.body());
        assertThat(result.propertyNames()).containsExactlyInAnyOrder("compiled", "output", "fingerprint");
        assertThat(result.get("compiled").asBoolean()).isTrue();
        assertThat(result.get("output").asString()).isEmpty();
        assertThat(result.get("fingerprint")).isEqualTo(get().get("fingerprint"));
        assertThat(valuesFile()).content().contains("$color-primary: #112233,");
        assertThat(site.resolve(MARKER)).exists();
        assertThat(get().get("values").get("color-primary").asString()).isEqualTo("#112233");
    }

    @Test
    void keepsTheFileWhenItDoesNotCompile() throws Exception {
        wrapper("echo 'Sass says no'; exit 1");

        HttpResponse<String> response = admin.put(DESIGN, body(defaults()));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode result = JSON.readTree(response.body());
        assertThat(result.get("compiled").asBoolean()).isFalse();
        assertThat(result.get("output").asString()).isEqualTo("Sass says no\n");
        assertThat(valuesFile()).exists();

        // The same screen saves again once the cause is gone.
        wrapper("echo built > " + MARKER);
        response = admin.put(DESIGN,
                "{\"fingerprint\": " + result.get("fingerprint") + ", \"values\": " + defaults() + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).get("compiled").asBoolean()).isTrue();
    }

    @Test
    void aScreenSavesTwiceInARow() throws Exception {
        String fingerprint = get().get("fingerprint").asString();
        assertThat(fingerprint).as("no file yet").isEqualTo("none");

        for (String space : List.of("10px", "12px")) {
            ObjectNode values = defaults();
            values.put("space", space);
            HttpResponse<String> response = admin.put(DESIGN,
                    "{\"fingerprint\": \"" + fingerprint + "\", \"values\": " + values + "}");
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(valuesFile()).content().contains("$space: " + space);
            fingerprint = JSON.readTree(response.body()).get("fingerprint").asString();
        }
    }

    @Test
    void refusesToOverwriteAFileThatChangedSinceItWasRead() throws Exception {
        String beforeTheFile = body(defaults());
        save(beforeTheFile);
        delete(site.resolve(MARKER));
        String written = Files.readString(valuesFile());
        String beforeTheHand = body(defaults());
        String byHand = written.replace("$colors: ()", "$colors: ('accent': red)") + "// mine\n";

        for (String onDisk : List.of(byHand, written.replace("8px", "9px"))) {
            Files.writeString(valuesFile(), onDisk);
            for (String request : List.of(beforeTheFile, beforeTheHand)) {
                HttpResponse<String> response = admin.put(DESIGN, request);

                assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
                assertThat(JSON.readTree(response.body())).isEqualTo(JSON.readTree("""
                        {"detail": "The values file has changed since it was read, so nothing was saved.",
                         "problems": []}"""));
                assertThat(valuesFile()).content().isEqualTo(onDisk);
            }
        }
        // Also when the file is gone.
        Files.delete(valuesFile());
        assertThat(admin.put(DESIGN, beforeTheHand).statusCode()).isEqualTo(409);
        assertNothingWritten();
    }

    @Test
    void refusesARequestThatDoesNotSayWhatWasRead() throws Exception {
        for (String fingerprint : List.of("", "\"fingerprint\": null, ", "\"fingerprint\": 7, ",
                "\"fingerprint\": {}, ")) {
            HttpResponse<String> response = admin.put(DESIGN, "{" + fingerprint + "\"values\": " + defaults() + "}");

            assertThat(errors(response).propertyNames()).as(fingerprint).containsExactly("fingerprint");
        }
        assertNothingWritten();
    }

    @Test
    void saysWhereAFontFileOutsideAFamilysFolderBelongs() throws Exception {
        font("Inter-Bold.woff2");

        JsonNode design = get();

        assertThat(design.get("fonts").size()).isEqualTo(3);
        assertThat(design.get("fontProblems").valueStream().map(JsonNode::asString)).containsExactly(
                "Inter-Bold.woff2 is not read; a font file belongs in a folder that is named after its font family.");
        assertThat(design.get("fontsChanged").asBoolean()).isFalse();
    }

    @Test
    void aBuildThatCannotRunIsAFailedCompile() throws Exception {
        // The build takes its own output away.
        wrapper("rm \"$(readlink /proc/$$/fd/1)\"");

        HttpResponse<String> response = admin.put(DESIGN, body(defaults()));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).get("compiled").asBoolean()).isFalse();
        assertThat(JSON.readTree(response.body()).get("output").asString()).contains("output could not be read");
        assertThat(valuesFile()).exists();
    }

    @Test
    void rejectsAValueThatCouldCloseTheMap() throws Exception {
        ObjectNode values = defaults();
        values.put("color-primary", "#fff); @import 'x'");

        HttpResponse<String> response = admin.put(DESIGN, body(values));

        assertThat(errors(response).propertyNames()).containsExactly("color-primary");
        assertNothingWritten();
    }

    @Test
    void reportsEveryErrorAtOnce() throws Exception {
        ObjectNode values = defaults();
        values.put("space", "8");
        values.put("font-text", "Nowhere");
        values.put("colour", "red");
        values.remove("radius");

        HttpResponse<String> response = admin.put(DESIGN, """
                {%s, "colors": [{"name": "accent", "value": "x"}], "faces": {"no.woff2": {}}}"""
                .formatted(read(values)));

        assertThat(errors(response).propertyNames()).containsExactlyInAnyOrder("space", "font-text", "colour",
                "radius", "colors[0].value", "faces[no.woff2]");
        assertNothingWritten();
    }

    @Test
    void aMalformedBodyIsNeverAServerError() throws Exception {
        font("Odd/Odd.woff2");
        String values = read(defaults());
        List<String> notJson = List.of("", "{", "values", "{\"values\": {}} more", "[".repeat(5000));
        Map<String, String> invalid = new TreeMap<>(Map.of(
                "null", "values", "[]", "values", "\"values\"", "values", "7", "values", "{}", "values",
                "{\"values\": null}", "values", "{\"values\": []}", "values", "{\"values\": \"x\"}", "values"));
        for (String wrong : List.of("null", "7", "true", "[]", "{}")) {
            invalid.put(body(defaults()).replace("\"#2f5d8a\"", wrong), "color-primary");
        }
        ObjectNode unset = defaults();
        unset.putNull("radius-small");
        invalid.put(body(unset), "radius-small");
        for (String colours : List.of("null", "{}", "\"red\"")) {
            invalid.put("{" + values + ", \"colors\": " + colours + "}", "colors");
        }
        for (String colour : List.of("null", "7", "[]", "{}", "{\"name\": null, \"value\": null}",
                "{\"name\": 7, \"value\": \"red\"}")) {
            invalid.put("{" + values + ", \"colors\": [" + colour + "]}", "colors[0].name");
        }
        invalid.put("{" + values + ", \"colors\": [{\"name\": \"accent\", \"value\": 7}]}",
                "colors[0].value");
        for (String faces : List.of("null", "[]", "7", "\"x\"")) {
            invalid.put("{" + values + ", \"faces\": " + faces + "}", "faces");
        }
        for (String face : List.of("null", "7", "[]", "{}", "{\"weight\": null, \"style\": null}",
                "{\"weight\": 700, \"style\": \"normal\"}", "{\"weight\": \"700\"}")) {
            invalid.put("{" + values + ", \"faces\": {\"Odd/Odd.woff2\": " + face + "}}",
                    "faces[Odd/Odd.woff2]");
        }

        for (String body : notJson) {
            assertThat(admin.put(DESIGN, body).statusCode()).as(body).isEqualTo(400);
        }
        for (Map.Entry<String, String> request : invalid.entrySet()) {
            HttpResponse<String> response = admin.put(DESIGN, request.getKey());
            assertThat(errors(response).propertyNames()).as(request.getKey()).contains(request.getValue());
        }
        assertNothingWritten();
    }

    @Test
    void refusesToOverwriteAnUnreadableFile() throws Exception {
        byte[] content = "@forward 'aquila/design/tokens' with ($space: 4px * 2);\n".getBytes(StandardCharsets.UTF_8);
        Files.write(valuesFile(), content);

        JsonNode design = get();
        HttpResponse<String> response = admin.put(DESIGN, body(defaults()));

        assertThat(design.get("readable").asBoolean()).isFalse();
        assertThat(design.get("problems").isEmpty()).isFalse();
        assertThat(design.get("content").asString()).isEqualTo(new String(content, StandardCharsets.UTF_8));
        assertThat(design.get("values").isNull()).isTrue();
        assertThat(design.get("colors").isNull()).isTrue();
        assertThat(response.statusCode()).isEqualTo(409);
        JsonNode conflict = JSON.readTree(response.body());
        assertThat(conflict.propertyNames()).containsExactlyInAnyOrder("detail", "problems");
        assertThat(conflict.get("detail").asString())
                .isEqualTo("The values file cannot be read as design values, so nothing was saved.");
        assertThat(conflict.get("problems")).isEqualTo(design.get("problems"));
        assertThat(Files.readAllBytes(valuesFile())).isEqualTo(content);
        assertThat(site.resolve(MARKER)).doesNotExist();
    }

    @Test
    void writesOnlyTheValuesFile() throws Exception {
        font("Inter/Inter-Bold.woff2");
        Map<String, String> before = tree();

        assertThat(admin.put(DESIGN, body(defaults())).statusCode()).isEqualTo(200);

        Map<String, String> after = tree();
        assertThat(after.keySet()).containsAll(before.keySet());
        after.entrySet().removeIf(entry -> entry.getValue().equals(before.get(entry.getKey())));
        assertThat(after.keySet()).containsExactlyInAnyOrder(MARKER, "src/main/sass/_values.scss");
    }

    @Test
    void offersAFontFromTheFolder() throws Exception {
        font("Inter/Inter-Bold.woff2");
        font("Inter/Inter.woff2");
        font("Bad_name/Bad-Regular.woff2");
        font("Legacy/Legacy.ttf");

        JsonNode design = get();

        assertThat(design.get("fonts").size()).isEqualTo(4);
        assertThat(design.get("fonts").get(3)).isEqualTo(JSON.readTree("""
                {"key": "Inter", "label": "Inter", "builtIn": false,
                 "faces": [{"file": "Inter/Inter-Bold.woff2", "weight": "700", "style": "normal"}],
                 "unplaced": ["Inter/Inter.woff2"], "problems": [], "clashed": []}"""));
        assertThat(design.get("fontProblems").valueStream().map(JsonNode::asString))
                .satisfiesExactly(problem -> assertThat(problem).startsWith("Bad_name "),
                        problem -> assertThat(problem).startsWith("Legacy/Legacy.ttf "));
        ObjectNode values = defaults();
        values.put("font-text", "Inter");
        assertThat(admin.put(DESIGN, body(values)).statusCode()).isEqualTo(200);
        assertThat(valuesFile()).content().contains("$font-text: 'Inter',", "file: 'Inter/Inter-Bold.woff2'");
    }

    @Test
    void savesASitesColour() throws Exception {
        HttpResponse<String> response = admin.put(DESIGN, """
                {%s, "colors": [{"name": "accent", "value": "#e07a1f"}]}""".formatted(read(defaults())));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(valuesFile()).content().contains("$colors: ('accent': #e07a1f),");
        assertThat(get().get("colors")).isEqualTo(JSON.readTree("[{\"name\": \"accent\", \"value\": \"#e07a1f\"}]"));
    }

    @Test
    void rejectsASitesColourNamedAsABuiltIn() throws Exception {
        HttpResponse<String> response = admin.put(DESIGN, """
                {%s, "colors": [{"name": "primary", "value": "#e07a1f"}]}""".formatted(read(defaults())));

        assertThat(errors(response).propertyNames()).containsExactly("colors[0].name");
        assertNothingWritten();
    }

    @Test
    void placesAFontFileByHand() throws Exception {
        font("Odd/Odd.woff2");
        assertThat(get().get("fonts").get(3).get("unplaced").get(0).asString()).isEqualTo("Odd/Odd.woff2");
        ObjectNode values = defaults();
        values.put("font-text", "Odd");
        assertThat(errors(admin.put(DESIGN, body(values))).propertyNames()).containsExactly("font-text");

        HttpResponse<String> response = admin.put(DESIGN, """
                {%s, "faces": {"Odd/Odd.woff2": {"weight": "700", "style": "italic"}}}""".formatted(read(values)));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(valuesFile()).content()
                .contains("$font-families: ('Odd': ((weight: 700, style: italic, file: 'Odd/Odd.woff2'),)),");
        assertThat(get().get("fonts").get(3).get("faces")).isEqualTo(JSON.readTree(
                "[{\"file\": \"Odd/Odd.woff2\", \"weight\": \"700\", \"style\": \"italic\"}]"));
    }

    @Test
    void keepsColoursAndPlacementsWhenTheRequestLeavesThemOut() throws Exception {
        font("Odd/Odd.woff2");
        assertThat(admin.put(DESIGN, """
                {%s, "colors": [{"name": "accent", "value": "red"}],
                 "faces": {"Odd/Odd.woff2": {"weight": "300", "style": "normal"}}}""".formatted(read(defaults())))
                .statusCode()).isEqualTo(200);
        String saved = Files.readString(valuesFile());

        HttpResponse<String> response = admin.put(DESIGN, body(defaults()));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(valuesFile()).content().isEqualTo(saved).contains("'accent': red", "weight: 300");
    }

    @Test
    void aPlacementOfTheRequestDoesNotTakeAHandPlacedFilesSlot() throws Exception {
        // One name says nothing, the other something else than what was chosen: both were placed by hand.
        for (String placed : List.of("Odd/A.woff2", "Odd/Odd-Bold.woff2")) {
            freshSite();
            font(placed);
            font("Odd/B.woff2");
            save(faces(placed, "400"));
            byte[] saved = Files.readAllBytes(valuesFile());
            delete(site.resolve(MARKER));

            HttpResponse<String> response = admin.put(DESIGN, faces("Odd/B.woff2", "400"));

            JsonNode errors = errors(response);
            assertThat(errors.propertyNames()).containsExactly("faces[Odd/B.woff2]");
            assertThat(errors.get("faces[Odd/B.woff2]").asString()).contains(placed);
            assertThat(Files.readAllBytes(valuesFile())).isEqualTo(saved);
            assertThat(site.resolve(MARKER)).doesNotExist();
        }
    }

    @Test
    void swapsTheFacesOfTwoHandPlacedFiles() throws Exception {
        font("Odd/A.woff2");
        font("Odd/B.woff2");
        save(faces("Odd/A.woff2", "400", "Odd/B.woff2", "700"));

        save(faces("Odd/B.woff2", "400", "Odd/A.woff2", "700"));

        assertThat(valuesFile()).content().contains("(weight: 700, style: normal, file: 'Odd/A.woff2')",
                "(weight: 400, style: normal, file: 'Odd/B.woff2')");
    }

    @Test
    void aPlacementOfTheRequestBeatsWhatAFilesNameSays() throws Exception {
        font("Odd/Odd-Regular.woff2");
        font("Odd/B.woff2");
        save(body(defaults()));
        assertThat(valuesFile()).content().contains("file: 'Odd/Odd-Regular.woff2'");

        save(faces("Odd/B.woff2", "400"));

        assertThat(valuesFile()).content().contains("file: 'Odd/B.woff2'").doesNotContain("Odd-Regular");
        JsonNode family = get().get("fonts").get(3);
        assertThat(family.get("unplaced").valueStream().map(JsonNode::asString))
                .containsExactly("Odd/Odd-Regular.woff2");
        assertThat(family.get("problems").valueStream().map(JsonNode::asString))
                .singleElement().asString().contains("Odd/B.woff2", "Odd/Odd-Regular.woff2");
        assertThat(family.get("clashed").valueStream().map(JsonNode::asString))
                .containsExactly("Odd/Odd-Regular.woff2");
    }

    @Test
    void saysWhenTheValuesFileIsBehindTheFontsFolder() throws Exception {
        assertThat(fontsChanged()).as("no fonts, no file").isFalse();
        font("Inter/Inter-Bold.woff2");
        assertThat(fontsChanged()).as("a file the values file does not have yet").isTrue();
        save(body(defaults()));
        assertThat(fontsChanged()).as("straight after a save").isFalse();

        font("Inter/Inter-Regular.woff2");
        assertThat(fontsChanged()).as("a file added").isTrue();
        save(body(defaults()));
        assertThat(fontsChanged()).isFalse();

        delete(site.resolve("src/main/resources/static/fonts/Inter/Inter-Bold.woff2"));
        assertThat(fontsChanged()).as("a file removed").isTrue();
        save(body(defaults()));
        assertThat(fontsChanged()).isFalse();

        // A file that only waits to be placed changes nothing a save would write.
        font("Inter/Inter.woff2");
        assertThat(fontsChanged()).isFalse();

        Files.writeString(valuesFile(), "nonsense");
        font("Inter/Inter-Light.woff2");
        assertThat(fontsChanged()).as("an unreadable file").isFalse();
    }

    private boolean fontsChanged() throws Exception {
        return get().get("fontsChanged").asBoolean();
    }

    @Test
    void saysWhichFilesLostAClash() throws Exception {
        // Two names that say the same, and one that says nothing.
        font("Odd/Odd-Regular.woff2");
        font("Odd/OddRegular.woff2");
        font("Odd/Odd.woff2");

        JsonNode family = get().get("fonts").get(3);

        assertThat(family.get("unplaced").valueStream().map(JsonNode::asString))
                .containsExactly("Odd/Odd.woff2", "Odd/OddRegular.woff2");
        assertThat(family.get("clashed").valueStream().map(JsonNode::asString))
                .containsExactly("Odd/OddRegular.woff2");
    }

    @Test
    void oneSaveRunsAtATime() throws Exception {
        // mkdir fails when the folder is there, so a build that starts during another one says so.
        wrapper("""
                mkdir building || { echo overlap >> builds; exit 1; }
                echo start >> builds
                sleep 2
                echo end >> builds
                rmdir building""");
        ObjectNode first = defaults();
        first.put("color-primary", "#111111");
        ObjectNode second = defaults();
        second.put("color-primary", "#222222");

        try (ExecutorService senders = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> one = senders.submit(() -> admin.put(DESIGN, body(first)));
            long giveUp = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (Files.notExists(site.resolve("building"))) {
                assertThat(System.nanoTime()).as("the first build started").isLessThan(giveUp);
                Thread.sleep(10);
            }
            // The file is written before the build starts, so this one has read what the first one saved.
            String afterTheFirst = body(second);
            Future<HttpResponse<String>> two = senders.submit(() -> admin.put(DESIGN, afterTheFirst));
            // A GET does not wait for the build.
            get();
            assertThat(site.resolve("building")).exists();

            for (Future<HttpResponse<String>> sent : List.of(one, two)) {
                HttpResponse<String> response = sent.get();
                assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
                assertThat(JSON.readTree(response.body()).get("compiled").asBoolean()).as(response.body()).isTrue();
            }
        }
        assertThat(site.resolve("builds")).content().isEqualTo("start\nend\nstart\nend\n");
        assertThat(valuesFile()).content().contains("$color-primary: #222222,");
    }

    @Test
    void rejectsAFaceForAFileOutsideTheFolder() throws Exception {
        font("Odd/Odd.woff2");
        String face = "{\"weight\": \"400\", \"style\": \"normal\"}";

        for (String file : List.of("../../pom.xml", site.resolve("pom.xml").toString(),
                site.resolve("src/main/resources/static/fonts/Odd/Odd.woff2").toString(), "Odd/../Odd/Odd.woff2")) {
            HttpResponse<String> response = admin.put(DESIGN,
                    "{" + read(defaults()) + ", \"faces\": {\"" + file + "\": " + face + "}}");

            assertThat(errors(response).propertyNames()).containsExactly("faces[" + file + "]");
        }
        assertNothingWritten();
    }

    @Test
    void rejectsAFaceWithAWeightThatDoesNotExist() throws Exception {
        font("Odd/Odd.woff2");

        for (String face : List.of("{\"weight\": \"450\", \"style\": \"normal\"}",
                "{\"weight\": \"400); @import 'x'\", \"style\": \"normal\"}",
                "{\"weight\": \"400\", \"style\": \"oblique\"}")) {
            HttpResponse<String> response = admin.put(DESIGN,
                    "{" + read(defaults()) + ", \"faces\": {\"Odd/Odd.woff2\": " + face + "}}");

            assertThat(errors(response).propertyNames()).containsExactly("faces[Odd/Odd.woff2]");
        }
        assertNothingWritten();
    }

    @Test
    void rejectsTwoFacesOfAFamilyAlike() throws Exception {
        font("Odd/A.woff2");
        font("Odd/B.woff2");
        String face = "{\"weight\": \"400\", \"style\": \"normal\"}";

        HttpResponse<String> response = admin.put(DESIGN, """
                {%s, "faces": {"Odd/A.woff2": %s, "Odd/B.woff2": %s}}""".formatted(read(defaults()), face, face));

        assertThat(errors(response).propertyNames()).containsExactly("faces[Odd/B.woff2]");
        assertNothingWritten();
    }

    @Test
    void writesNothingWhenAFontFolderCannotBeListed() throws Exception {
        font("Odd/Odd.woff2");
        Path family = site.resolve("src/main/resources/static/fonts/Odd");
        Files.setPosixFilePermissions(family, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(family), "the user can read any folder");

            assertThat(admin.put(DESIGN, body(defaults())).statusCode()).isEqualTo(500);
            assertNothingWritten();
        } finally {
            Files.setPosixFilePermissions(family, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    private void save(String body) throws Exception {
        HttpResponse<String> response = admin.put(DESIGN, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    /** The default values, and each file placed as normal with the weight that follows it. */
    private static String faces(String... filesAndWeights) {
        ObjectNode faces = JSON.createObjectNode();
        for (int i = 0; i < filesAndWeights.length; i += 2) {
            faces.putObject(filesAndWeights[i]).put("weight", filesAndWeights[i + 1]).put("style", "normal");
        }
        return "{" + read(defaults()) + ", \"faces\": " + faces + "}";
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private JsonNode get() throws Exception {
        HttpResponse<String> response = admin.get(DESIGN);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static ObjectNode defaults() {
        ObjectNode values = JSON.createObjectNode();
        DesignValues.defaults().forEach(values::put);
        return values;
    }

    private static String body(ObjectNode values) {
        return "{" + read(values) + "}";
    }

    /** What a screen sends that has read the values file as it is now: which file that was, and these values. */
    private static String read(ObjectNode values) {
        return "\"fingerprint\": \"" + new ValuesFile(valuesFile()).read().fingerprint() + "\", \"values\": " + values;
    }

    private static JsonNode errors(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(422);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.propertyNames()).containsExactly("errors");
        return body.get("errors");
    }

    private static Path valuesFile() {
        return site.resolve("src/main/sass/_values.scss");
    }

    private static void assertNothingWritten() {
        assertThat(valuesFile()).doesNotExist();
        assertThat(site.resolve(MARKER)).doesNotExist();
    }

    private static void wrapper(String script) throws IOException {
        Files.writeString(site.resolve("mvnw"), "#!/bin/sh\n" + script + "\n");
    }

    private static void font(String file) throws IOException {
        Path path = site.resolve("src/main/resources/static/fonts").resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "font");
    }

    /** Every file under the site, with its content and when it was last changed. */
    private static Map<String, String> tree() throws IOException {
        Map<String, String> tree = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(site)) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                tree.put(site.relativize(path).toString(),
                        Files.getLastModifiedTime(path) + " " + Files.readString(path));
            }
        }
        return tree;
    }

    private static void delete(Path path) throws IOException {
        if (Files.notExists(path)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path each : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(each);
            }
        }
    }
}
