package dev.aquilacms.design.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
    void returnsTheEndOfALotOfOutput() throws IOException {
        // Each \u00e9 is two bytes, so that the 64 KB begin inside one.
        SassCompiler compiler = new SassCompiler(
                site("head -c 1000000 /dev/zero | sed 's/\\x00/\u00e9/g'; echo; echo end"), Duration.ofSeconds(30));

        SassCompiler.Result result = compiler.compile();

        assertThat(result.compiled()).isTrue();
        assertThat(result.output()).endsWith("\u00e9\nend\n").matches("\u00e9+\nend\n");
        assertThat(result.output().getBytes(StandardCharsets.UTF_8)).hasSize(64 * 1024 - 1);
    }

    @Test
    void reportsThatThereIsNoPlaceForTheOutput() throws IOException {
        SiteSource site = site("touch started");

        SassCompiler.Result result =
                new SassCompiler(site, Duration.ofSeconds(30), folder.resolve("missing")).compile();

        assertThat(result.compiled()).isFalse();
        assertThat(result.output()).startsWith("The build could not be started: no file could be made for its output");
        assertThat(folder.resolve("started")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void reportsThatTheOutputCannotBeRead(int exit, @TempDir Path logs) throws IOException {
        SassCompiler compiler =
                new SassCompiler(site("rm " + logs + "/*; exit " + exit), Duration.ofSeconds(30), logs);

        SassCompiler.Result result = compiler.compile();

        assertThat(result.compiled()).isFalse();
        assertThat(result.output())
                .startsWith("The build ended with exit code " + exit + ", but its output could not be read");
    }

    @Test
    void stopsABuildWhoseInputCannotBeClosed(@TempDir Path logs) throws IOException {
        Process build = new ProcessBuilder("sleep", "60").start();
        SassCompiler compiler = new SassCompiler(site("exit 0"), Duration.ofSeconds(30), logs);

        SassCompiler.Result result =
                compiler.finish(new WithoutInput(build), Files.createFile(logs.resolve("build.log")));

        assertThat(result.compiled()).isFalse();
        assertThat(result.output()).startsWith("The build was stopped, because its input could not be closed");
        assertThat(build.isAlive()).isFalse();
    }

    /** A running process whose input fails when it is closed. */
    private static final class WithoutInput extends Process {

        private final Process process;

        WithoutInput(Process process) {
            this.process = process;
        }

        @Override
        public OutputStream getOutputStream() {
            return new OutputStream() {
                @Override
                public void write(int b) {
                }

                @Override
                public void close() throws IOException {
                    throw new IOException("Broken pipe");
                }
            };
        }

        @Override
        public InputStream getInputStream() {
            return process.getInputStream();
        }

        @Override
        public InputStream getErrorStream() {
            return process.getErrorStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            return process.waitFor();
        }

        @Override
        public int exitValue() {
            return process.exitValue();
        }

        @Override
        public void destroy() {
            process.destroy();
        }

        @Override
        public Process destroyForcibly() {
            process.destroyForcibly();
            return this;
        }

        @Override
        public ProcessHandle toHandle() {
            return process.toHandle();
        }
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
