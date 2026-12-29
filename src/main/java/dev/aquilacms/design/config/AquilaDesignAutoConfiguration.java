package dev.aquilacms.design.config;

import dev.aquilacms.cms.config.AquilaCmsAutoConfiguration;
import dev.aquilacms.design.editor.DesignEditorConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

/**
 * Adds the module's Java part to a site that has it on the classpath. The design values themselves are Sass, which the
 * site compiles; what there is to run is the Design screen, and that is off unless switched on (see
 * {@link DesignEditorConfiguration}). The module follows the CMS's own conditions: a servlet web application with
 * {@code aquila.cms.enabled} not false.
 */
@AutoConfiguration(after = AquilaCmsAutoConfiguration.class)
@ConditionalOnWebApplication(type = Type.SERVLET)
@ConditionalOnProperty(prefix = "aquila.cms", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AquilaDesignProperties.class)
@Import(DesignEditorConfiguration.class)
public class AquilaDesignAutoConfiguration {}
