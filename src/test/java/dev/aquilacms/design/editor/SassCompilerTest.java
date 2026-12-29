package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SassCompilerTest {

    @TempDir
    Path folder;

    @Test
    void reportsSuccess() throws IOException {
        SassCompiler compiler = new SassCompiler(site("echo \"$@\"; pwd -P; echo warned >&2"));

        SassCompiler.Result result = compiler.compile();

        assertThat(result.compiled()).isTrue();
        assertThat(result.output()).isEqualTo("-q -o process-resources\n" + folder.toRealPath() + "\nwarned\n");
    }

    @Test
    void reportsFailureWithTheOutput() throws IOException {
        SassCompiler compiler = new SassCompiler(site("echo 'Undefined variable.' >&2; exit 1"));

        SassCompiler.Result result = compiler.compile();

        assertThat(result.compiled()).isFalse();
        assertThat(result.output()).isEqualTo("Undefined variable.\n");
    }

    @Test
    void reportsABuildThatCannotBeStarted() throws IOException {
        SiteSource site = site("exit 0");
        Files.delete(folder.resolve("mvnw"));

        SassCompiler.Result result = new SassCompiler(site).compile();

        assertThat(result.compiled()).isFalse();
        assertThat(result.output()).contains("could not be started");
    }

    @Test
    void doesNotBlockOnALotOfOutput() throws IOException {
        SassCompiler compiler = new SassCompiler(site("head -c 2000000 /dev/zero | tr '\\0' x"),
                Duration.ofSeconds(30));

        SassCompiler.Result result = compiler.compile();

        assertThat(result.compiled()).isTrue();
        assertThat(result.output()).hasSize(2_000_000);
    }

    @Test
    void givesUpAfterTheTimeout() throws IOException {
        SassCompiler compiler = new SassCompiler(site("echo begun; sleep 60 & echo $! > child; wait"),
                Duration.ofSeconds(1));

        long start = System.nanoTime();
        SassCompiler.Result result = compiler.compile();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(20));
        assertThat(result.compiled()).isFalse();
        assertThat(result.output()).startsWith("begun\n").contains("did not finish within 1 seconds");
        long child = Long.parseLong(Files.readString(folder.resolve("child")).strip());
        assertThat(ProcessHandle.of(child).map(ProcessHandle::isAlive).orElse(false)).isFalse();
    }

    private SiteSource site(String script) throws IOException {
        SiteSourceTest.sourceTree(folder);
        Path wrapper = folder.resolve("mvnw");
        Files.writeString(wrapper, "#!/bin/sh\n" + script + "\n");
        Files.setPosixFilePermissions(wrapper, PosixFilePermissions.fromString("rwxr-xr-x"));
        return new SiteSource(folder);
    }
}
