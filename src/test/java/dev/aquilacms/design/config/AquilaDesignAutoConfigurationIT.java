package dev.aquilacms.design.config;

import static org.assertj.core.api.Assertions.assertThat;

import dev.aquilacms.cms.admin.AdminPlugin;
import dev.aquilacms.cms.config.AquilaCmsAutoConfiguration;
import dev.aquilacms.core.config.AquilaCoreAutoConfiguration;
import dev.aquilacms.design.editor.DesignEditorConfiguration;
import dev.aquilacms.design.editor.DesignEditorController;
import dev.aquilacms.design.editor.FontFolder;
import dev.aquilacms.design.editor.SassCompiler;
import dev.aquilacms.design.editor.SiteSource;
import dev.aquilacms.design.editor.SiteSourceTest;
import dev.aquilacms.design.editor.ValuesFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;

class AquilaDesignAutoConfigurationIT {

    private static final String ENABLED = "aquila.design.editor.enabled=true";
    private static final Class<?>[] EDITOR =
            {DesignEditorConfiguration.class, SiteSource.class, ValuesFile.class, FontFolder.class,
                    SassCompiler.class, DesignEditorController.class};

    @TempDir
    Path folder;

    // A new database for each test's context.
    private final WebApplicationContextRunner site = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
                    TransactionAutoConfiguration.class, HibernateJpaAutoConfiguration.class,
                    DataJpaRepositoriesAutoConfiguration.class, JacksonAutoConfiguration.class,
                    ValidationAutoConfiguration.class, WebMvcAutoConfiguration.class, SecurityAutoConfiguration.class,
                    SecurityFilterAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class,
                    AquilaCoreAutoConfiguration.class, AquilaCmsAutoConfiguration.class,
                    AquilaDesignAutoConfiguration.class))
            .withPropertyValues("spring.datasource.url=jdbc:h2:mem:" + UUID.randomUUID(),
                    "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.open-in-view=false",
                    "aquila.cms.admin.password-hash={bcrypt}$2a$10$N4OfTSUU.uJ07WHd1e.gHeRnIcj8vtdVVyXOt73eS8UEe8JER5uFa",
                    "aquila.cms.media.storage-path=target/test-media");

    @Test
    void offByDefault() {
        site.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(AquilaDesignAutoConfiguration.class);
            for (Class<?> type : EDITOR) {
                assertThat(context).doesNotHaveBean(type);
            }
            assertThat(context.getBeansOfType(AdminPlugin.class).values()).doesNotContain(new AdminPlugin("design"));
        });
        site.withPropertyValues("aquila.design.editor.enabled=false", "aquila.design.editor.site-directory=" + folder)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    for (Class<?> type : EDITOR) {
                        assertThat(context).doesNotHaveBean(type);
                    }
                });
    }

    @Test
    void onInASourceTree() throws IOException {
        SiteSourceTest.sourceTree(folder);

        site.withPropertyValues(ENABLED, "aquila.design.editor.site-directory=" + folder).run(context -> {
            assertThat(context).hasNotFailed();
            for (Class<?> type : EDITOR) {
                assertThat(context).hasSingleBean(type);
            }
            assertThat(context.getBean(SiteSource.class).directory()).isEqualTo(folder);
        });
    }

    @Test
    void failsToStartOutsideASourceTree() {
        site.withPropertyValues(ENABLED, "aquila.design.editor.site-directory=" + folder)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("remove the property"));
    }

    @Test
    void failsAtStartupAlsoWhenBeansAreLazy() {
        site.withInitializer(context -> context.addBeanFactoryPostProcessor(new LazyInitializationBeanFactoryPostProcessor()))
                .withPropertyValues(ENABLED, "aquila.design.editor.site-directory=" + folder)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("remove the property"));
    }

    @Test
    void aRelativeSiteDirectoryIsResolvedAgainstTheWorkingDirectory() {
        // The module's own folder, which the tests run in, has no mvnw: the message shows what "." was taken to mean.
        site.withPropertyValues(ENABLED, "aquila.design.editor.site-directory=.")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining(Path.of("").toAbsolutePath() + " is not a site's"));
    }

    @Test
    void theSiteDirectoryIsTheWorkingDirectoryUnlessSet() {
        site.withPropertyValues(ENABLED)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining(Path.of("").toAbsolutePath() + " is not a site's"));
    }
}
