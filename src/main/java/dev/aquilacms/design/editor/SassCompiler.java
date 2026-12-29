package dev.aquilacms.design.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Compiles the site's Sass the way the site's own build does, by running its Maven Wrapper offline up to
 * {@code process-resources}. The command is always the same.
 */
public final class SassCompiler {

    /**
     * What a run of the build came to.
     *
     * @param compiled whether it succeeded
     * @param output   what it printed, errors included
     */
    public record Result(boolean compiled, String output) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final SiteSource site;
    private final Duration timeout;

    public SassCompiler(SiteSource site) {
        this(site, TIMEOUT);
    }

    SassCompiler(SiteSource site, Duration timeout) {
        this.site = site;
        this.timeout = timeout;
    }

    /** Runs the build and waits for it, but no longer than the timeout. */
    public Result compile() {
        try {
            // The output goes to a file, so that the build never waits for someone to read it, and nothing it started
            // can keep this method waiting.
            Path output = Files.createTempFile("aquila-design-build", ".log");
            try {
                return run(output);
            } finally {
                Files.deleteIfExists(output);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Result run(Path output) throws IOException {
        ProcessBuilder build = new ProcessBuilder(
                List.of(site.directory().resolve("mvnw").toString(), "-q", "-o", "process-resources"))
                .directory(site.directory().toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile());
        Process process;
        try {
            process = build.start();
        } catch (IOException e) {
            return new Result(false, "The build could not be started: " + e.getMessage());
        }
        try {
            // The build is given no input.
            process.getOutputStream().close();
            if (process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                return new Result(process.exitValue() == 0, read(output));
            }
            stop(process);
            return new Result(false,
                    read(output) + "The build did not finish within " + timeout.toSeconds() + " seconds.\n");
        } catch (InterruptedException e) {
            stop(process);
            Thread.currentThread().interrupt();
            return new Result(false, read(output) + "The build was interrupted.\n");
        }
    }

    /** Kills the build and everything it started, and waits a moment for them to be gone. */
    private static void stop(Process process) {
        // Listed first: once the build is gone, what it started is no longer known as its own.
        List<ProcessHandle> started = process.descendants().toList();
        process.destroyForcibly();
        started.forEach(ProcessHandle::destroyForcibly);
        try {
            process.waitFor(5, TimeUnit.SECONDS);
            for (ProcessHandle handle : started) {
                handle.onExit().get(5, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            // It has been killed; there is nothing more to do about it.
        }
    }

    private static String read(Path output) throws IOException {
        // Not Files.readString, which fails on bytes that are not UTF-8.
        return new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
    }
}
