package dev.aquilacms.design.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The module's settings, {@code aquila.design.*} in application.yml.
 *
 * @param editor the Design screen's settings
 */
@ConfigurationProperties("aquila.design")
public record AquilaDesignProperties(@DefaultValue Editor editor) {

    /**
     * {@code aquila.design.editor.*}: the screen writes into the site's source code, so it is off unless switched on.
     *
     * @param enabled       {@code true} switches the Design screen on, on a developer's machine
     * @param siteDirectory the site's source folder; a relative path, or none, starts at the directory the application
     *                      runs in
     */
    // Text, not a Path: binding a relative one, Spring would first look for it on the classpath.
    public record Editor(@DefaultValue("false") boolean enabled, @DefaultValue("") String siteDirectory) {}
}
