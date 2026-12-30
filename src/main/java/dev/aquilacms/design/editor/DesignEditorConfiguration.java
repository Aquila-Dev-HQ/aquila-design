package dev.aquilacms.design.editor;

import dev.aquilacms.cms.admin.AdminPlugin;
import dev.aquilacms.design.config.AquilaDesignProperties;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * The beans of the Design screen. None of them exists unless {@code aquila.design.editor.enabled} is true: the screen
 * writes into the site's source code.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "aquila.design.editor", name = "enabled", havingValue = "true")
public class DesignEditorConfiguration {

    // Never lazy, even in a site with spring.main.lazy-initialization: a property left on where there is no source tree
    // must stop the startup, not wait for the first request.
    @Bean
    @Lazy(false)
    SiteSource aquilaDesignSiteSource(AquilaDesignProperties properties) {
        return new SiteSource(Path.of(properties.editor().siteDirectory()));
    }

    /** The site's values file, {@code src/main/sass/_values.scss}: what the screen reads and a save replaces. */
    @Bean
    ValuesFile aquilaDesignValuesFile(SiteSource source) {
        return new ValuesFile(source.valuesFile());
    }

    /** The site's fonts folder, which is only read: the font files a save may declare. */
    @Bean
    FontFolder aquilaDesignFontFolder(SiteSource source) {
        return new FontFolder(source.fontsDirectory());
    }

    /** Runs the site's own build after a save, so that the new values reach the compiled CSS. */
    @Bean
    SassCompiler aquilaDesignSassCompiler(SiteSource source) {
        return new SassCompiler(source);
    }

    // Says "this module has its own admin screen" (built from admin/ into the jar), so the admin app loads it. Declared
    // here, so that with the editor off the screen is not offered.
    @Bean
    AdminPlugin aquilaDesignAdminPlugin() {
        return new AdminPlugin("design");
    }

    // A @Bean of a @RestController class is mapped like any controller: a site scans only its own packages.
    @Bean
    DesignEditorController aquilaDesignEditorController(SiteSource source, ValuesFile values, FontFolder fonts,
            SassCompiler compiler) {
        return new DesignEditorController(source, values, fonts, compiler);
    }
}
