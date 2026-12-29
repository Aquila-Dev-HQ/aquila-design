package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import dev.aquilacms.core.AquilaStartupException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class SiteSourceTest {

    @TempDir
    Path folder;

    @Test
    void acceptsASourceTree() throws IOException {
        sourceTree(folder);

        SiteSource source = new SiteSource(folder.resolve("src/.."));

        assertThat(source.directory()).isEqualTo(folder);
        assertThat(source.valuesFile()).isEqualTo(folder.resolve("src/main/sass/_values.scss"));
        assertThat(source.fontsDirectory()).isEqualTo(folder.resolve("src/main/resources/static/fonts"));
    }

    @Test
    void refusesAFolderWithoutMvnw() throws IOException {
        sourceTree(folder);
        Path mvnw = folder.resolve("mvnw");

        Files.setPosixFilePermissions(mvnw, PosixFilePermissions.fromString("rw-r--r--"));
        assertRefused();
        Files.delete(mvnw);
        assertRefused();
        // A folder can be executed too, but it is not the wrapper.
        Files.createDirectory(mvnw);
        assertRefused();
    }

    @Test
    void refusesAFolderWithoutPom() throws IOException {
        sourceTree(folder);
        Files.delete(folder.resolve("pom.xml"));

        assertRefused();
    }

    @Test
    void refusesAFolderWithoutSass() throws IOException {
        sourceTree(folder);
        Path sass = folder.resolve("src/main/sass");

        Files.delete(sass);
        assertRefused();
        Files.createFile(sass);
        assertRefused();
    }

    @Test
    void refusesASassFolderThatCannotBeWritten() throws IOException {
        sourceTree(folder);
        Path sass = folder.resolve("src/main/sass");
        Files.setPosixFilePermissions(sass, PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            assumeFalse(Files.isWritable(sass), "the user running the tests may write anywhere");

            assertRefused();
        } finally {
            Files.setPosixFilePermissions(sass, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    void theMessageSaysToRemoveTheProperty() {
        assertThatThrownBy(() -> new SiteSource(folder))
                .isExactlyInstanceOf(AquilaStartupException.class)
                .hasMessage("aquila.design.editor.enabled is set, but " + folder + " is not a site's source folder "
                        + "(it needs pom.xml, mvnw and a writable src/main/sass). The Design screen writes into the "
                        + "site's code, so it runs only on a developer's machine: remove the property here.");
    }

    private void assertRefused() {
        assertThatThrownBy(() -> new SiteSource(folder)).isInstanceOf(AquilaStartupException.class);
    }

    /** Puts into the folder what makes it a site's source folder. */
    public static void sourceTree(Path folder) throws IOException {
        Files.createFile(folder.resolve("pom.xml"));
        Path mvnw = Files.createFile(folder.resolve("mvnw"));
        Files.setPosixFilePermissions(mvnw, PosixFilePermissions.fromString("rwxr-xr-x"));
        Files.createDirectories(folder.resolve("src/main/sass"));
    }
}
