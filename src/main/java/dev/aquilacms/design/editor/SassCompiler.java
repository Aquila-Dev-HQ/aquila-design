package dev.aquilacms.design.editor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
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
     * @param output   the end of what it printed, errors included: at most 64 KB; or why it could not be run
     */
    public record Result(boolean compiled, String output) {
    }

    // How long a build may take before it is stopped.
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    /** How much of the output is kept: its end, where the errors are. */
    private static final int OUTPUT_BYTES = 64 * 1024;

    private final SiteSource site;
    private final Duration timeout;
    private final Path temporaryFolder;

    /** A compiler for this site, with the usual timeout and the system's temporary folder. */
    public SassCompiler(SiteSource site) {
        this(site, TIMEOUT);
    }

    /** With another timeout, for tests. */
    SassCompiler(SiteSource site, Duration timeout) {
        this(site, timeout, Path.of(System.getProperty("java.io.tmpdir")));
    }

    /** With another timeout and another folder for the file that takes the build's output, for tests. */
    SassCompiler(SiteSource site, Duration timeout, Path temporaryFolder) {
        this.site = site;
        this.timeout = timeout;
        this.temporaryFolder = temporaryFolder;
    }

    /**
     * Runs the build and waits for it, but no longer than the timeout. A build that cannot be run or followed is a
     * failed one, not an exception: the values are written by then.
     */
    public Result compile() {
        Path output;
        try {
            // The output goes to a file, so that the build never waits for someone to read it, and nothing it started
            // can keep this method waiting.
            output = Files.createTempFile(temporaryFolder, "aquila-design-build", ".log");
        } catch (IOException e) {
            return new Result(false,
                    "The build could not be started: no file could be made for its output (" + e + ").\n");
        }
        try {
            return run(output);
        } finally {
            try {
                Files.deleteIfExists(output);
            } catch (IOException e) {
                // A file left in the temporary folder changes nothing about the build.
            }
        }
    }

    /**
     * Starts {@code mvnw -q -o process-resources} in the site's folder, printing to this file with errors and output
     * together, and waits for it. A build that cannot be started is a failed result.
     */
    private Result run(Path output) {
        ProcessBuilder build = new ProcessBuilder(
                List.of(site.directory().resolve("mvnw").toString(), "-q", "-o", "process-resources"))
                .directory(site.directory().toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile());
        try {
            return finish(build.start(), output);
        } catch (IOException e) {
            return new Result(false, "The build could not be started: " + e.getMessage());
        }
    }

    /**
     * Waits for a started build that prints to this file. A build that outlasts the timeout, or whose wait is
     * interrupted, is stopped and has failed; the result still holds the end of what it printed, with the reason after
     * it.
     */
    Result finish(Process process, Path output) {
        try {
            // The build is given no input.
            process.getOutputStream().close();
        } catch (IOException e) {
            stop(process);
            return new Result(false, "The build was stopped, because its input could not be closed (" + e + ").\n");
        }
        String ending = "";
        boolean succeeded = false;
        try {
            if (process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                succeeded = process.exitValue() == 0;
            } else {
                stop(process);
                ending = "The build did not finish within " + timeout.toSeconds() + " seconds.\n";
            }
        } catch (InterruptedException e) {
            stop(process);
            Thread.currentThread().interrupt();
            ending = "The build was interrupted.\n";
        }
        try {
            return new Result(succeeded, end(output) + ending);
        } catch (IOException e) {
            return new Result(false, (ending.isEmpty() ? "The build ended with exit code " + process.exitValue()
                    + ", but its" : ending + "Its") + " output could not be read (" + e + ").\n");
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

    /** The end of what the build printed, from the beginning of a character. */
    private static String end(Path output) throws IOException {
        try (SeekableByteChannel file = Files.newByteChannel(output)) {
            long start = Math.max(file.size() - OUTPUT_BYTES, 0);
            ByteBuffer bytes = ByteBuffer.allocate(OUTPUT_BYTES);
            file.position(start);
            while (bytes.hasRemaining() && file.read(bytes) >= 0) {
                // Until the end of the file, or of what is kept of it.
            }
            bytes.flip();
            // In UTF-8, the bytes of a character after its first are 10xxxxxx.
            while (start > 0 && bytes.hasRemaining() && (bytes.get(bytes.position()) & 0xC0) == 0x80) {
                bytes.get();
            }
            // Replaces bytes that are not UTF-8, where Files.readString would fail.
            return StandardCharsets.UTF_8.decode(bytes).toString();
        }
    }
}
