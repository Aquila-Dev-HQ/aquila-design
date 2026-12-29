package dev.aquilacms.design;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.designapp.DesignApp;
import dev.aquilacms.design.editor.SiteSourceTest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The module's own part of the admin: the script and stylesheet that Vite builds into the jar from {@code admin/}, and
 * the admin app's config response, which tells it to load them while the Design screen is switched on.
 */
class DesignAdminBundleIT {

    private static final String SCRIPT = "/cms/admin/plugins/design/plugin.js";
    private static final String STYLESHEET = "/cms/admin/plugins/design/plugin.css";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    static Path site;

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() throws IOException {
        SiteSourceTest.sourceTree(site);
        app = run("aquila.design.editor.enabled=true", "aquila.design.editor.site-directory=" + site);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void configListsTheDesignBundle() throws Exception {
        assertThat(plugins(app).valueStream().map(JsonNode::asString)).contains(STYLESHEET, SCRIPT);
    }

    @Test
    void bundleIsServedAndHasNoVueInside() throws Exception {
        HttpResponse<String> response = get(app, SCRIPT);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("registerScreen", "i-lucide-palette", "/design");
        // With Vue inside, the file would be many times this size and hold Vue's createApp.
        assertThat(response.body().length()).isLessThan(60_000);
        assertThat(response.body()).doesNotContain("createApp");
    }

    @Test
    void stylesheetIsServed() throws Exception {
        assertThat(get(app, STYLESHEET).statusCode()).isEqualTo(200);
    }

    @Test
    void switchedOffEditorOffersNoBundle() throws Exception {
        try (var off = run()) {
            assertThat(plugins(off)).isEmpty();
        }
    }

    private static ConfigurableApplicationContext run(String... properties) {
        String[] arguments = Stream.concat(Stream.of("server.port=0",
                        "spring.datasource.url=jdbc:h2:mem:design-bundle", "spring.jpa.hibernate.ddl-auto=validate",
                        "spring.jpa.open-in-view=false", "spring.flyway.enabled=false",
                        "aquila.cms.admin.password-hash={bcrypt}$2a$10$N4OfTSUU.uJ07WHd1e.gHeRnIcj8vtdVVyXOt73eS8UEe8JER5uFa",
                        "aquila.cms.media.storage-path=target/test-media"), Stream.of(properties))
                .map(property -> "--" + property)
                .toArray(String[]::new);
        return SpringApplication.run(DesignApp.class, arguments);
    }

    private static JsonNode plugins(ConfigurableApplicationContext site) throws Exception {
        HttpResponse<String> response = get(site, "/cms/api/admin/config");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).get("plugins");
    }

    private static HttpResponse<String> get(ConfigurableApplicationContext site, String path) throws Exception {
        String port = site.getEnvironment().getProperty("local.server.port");
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
