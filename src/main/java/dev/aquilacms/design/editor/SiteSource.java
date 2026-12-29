package dev.aquilacms.design.editor;

import dev.aquilacms.core.AquilaStartupException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The source folder of the site the application runs from: the only place the Design screen writes to. A packaged
 * application has none, so anything else is refused when the application starts.
 */
public final class SiteSource {

    private final Path directory;

    /**
     * @param directory the folder holding the site's {@code pom.xml}; a relative path starts at the working directory
     * @throws AquilaStartupException when the folder is not a site's source folder
     */
    public SiteSource(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
        Path wrapper = this.directory.resolve("mvnw");
        Path sass = this.directory.resolve("src/main/sass");
        if (!(Files.isRegularFile(this.directory.resolve("pom.xml"))
                && Files.isRegularFile(wrapper) && Files.isExecutable(wrapper)
                && Files.isDirectory(sass) && Files.isWritable(sass))) {
            throw new AquilaStartupException("aquila.design.editor.enabled is set, but " + this.directory
                    + " is not a site's source folder (it needs pom.xml, mvnw and a writable src/main/sass). The Design"
                    + " screen writes into the site's code, so it runs only on a developer's machine: remove the"
                    + " property here.");
        }
    }

    /** The source folder, absolute. */
    public Path directory() {
        return directory;
    }

    /** The file the site's design values are written in. */
    public Path valuesFile() {
        return directory.resolve("src/main/sass/_values.scss");
    }

    /** The folder the site's font files are in. */
    public Path fontsDirectory() {
        return directory.resolve("src/main/resources/static/fonts");
    }
}
