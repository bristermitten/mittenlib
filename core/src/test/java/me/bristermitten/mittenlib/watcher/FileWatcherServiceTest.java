package me.bristermitten.mittenlib.watcher;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import me.bristermitten.mittenlib.TestMittenLibConsumer;
import org.junit.jupiter.api.Test;

class FileWatcherServiceTest {

    @Test
    void testWatchingNormalFile() throws IOException, ExecutionException, InterruptedException {
        try (FileSystem fs = Jimfs.newFileSystem(Configuration.forCurrentPlatform())) {
            Path testDir = fs.getPath("/MittenLib");
            Files.createDirectories(testDir);
            Path testFile = testDir.resolve("test.txt");

            var ws = fs.newWatchService();

            FileWatcherService service =
                    new NativeFileWatcherService(() -> ws, new TestMittenLibConsumer(), Logger.getLogger("test"));

            CompletableFuture<Void> viewed = new CompletableFuture<>();
            service.addWatcher(new FileWatcher(testFile, event -> viewed.complete(null)))
                    .get();

            Files.writeString(testFile, "test");

            assertDoesNotThrow(() -> viewed.get());
        }
    }

    @Test
    void testWatchingSubdirectoryFile() throws IOException, ExecutionException, InterruptedException {
        try (FileSystem fs = Jimfs.newFileSystem(Configuration.forCurrentPlatform())) {
            Path testDir = fs.getPath("/MittenLib/Other/Sub");
            Files.createDirectories(testDir);
            Path testFile = testDir.resolve("test.txt");
            Files.createFile(testFile);

            var ws = fs.newWatchService();

            FileWatcherService service =
                    new NativeFileWatcherService(() -> ws, new TestMittenLibConsumer(), Logger.getLogger("test"));

            CompletableFuture<Void> viewed = new CompletableFuture<>();
            service.addWatcher(new FileWatcher(testFile, event -> viewed.complete(null)))
                    .get();

            Files.writeString(testFile, "test");

            assertDoesNotThrow(() -> viewed.get());
        }
    }

    @Test
    void testWatchingNewDirectoryAfterStarting() throws Exception {
        try (FileSystem fs = Jimfs.newFileSystem(Configuration.forCurrentPlatform())) {
            Path first = Files.createDirectories(fs.getPath("/first")).resolve("a.txt");
            Path second = Files.createDirectories(fs.getPath("/second")).resolve("b.txt");
            var ws = fs.newWatchService();
            FileWatcherService service =
                    new NativeFileWatcherService(() -> ws, new TestMittenLibConsumer(), Logger.getLogger("test"));
            service.addWatcher(new FileWatcher(first, event -> {})).get();
            CompletableFuture<Void> viewed = new CompletableFuture<>();
            service.addWatcher(new FileWatcher(second, event -> viewed.complete(null)))
                    .get();

            Files.writeString(second, "test");

            assertDoesNotThrow(() -> viewed.get(20, TimeUnit.SECONDS));
        }
    }

    @Test
    void testRemovingOneWatcherKeepsTheOthers() throws Exception {
        try (FileSystem fs = Jimfs.newFileSystem(Configuration.forCurrentPlatform())) {
            Path dir = Files.createDirectories(fs.getPath("/MittenLib"));
            var ws = fs.newWatchService();
            FileWatcherService service =
                    new NativeFileWatcherService(() -> ws, new TestMittenLibConsumer(), Logger.getLogger("test"));
            FileWatcher removed = new FileWatcher(dir.resolve("a.txt"), event -> {});
            CompletableFuture<Void> viewed = new CompletableFuture<>();
            service.addWatcher(removed).get();
            service.addWatcher(new FileWatcher(dir.resolve("b.txt"), event -> viewed.complete(null)))
                    .get();

            service.removeWatcher(removed);
            Files.writeString(dir.resolve("b.txt"), "test");

            assertDoesNotThrow(() -> viewed.get(20, TimeUnit.SECONDS));
        }
    }

    @Test
    void testFailureToStartDoesNotBlockOrFailWatchers() {
        FileWatcherService service = new NativeFileWatcherService(
                () -> {
                    throw new IllegalStateException("no watch service");
                },
                new TestMittenLibConsumer(),
                Logger.getLogger("test"));
        FileWatcher watcher = new FileWatcher(Path.of("config.yml"), event -> {});

        assertDoesNotThrow(() -> service.addWatcher(watcher).get(10, TimeUnit.SECONDS));
        assertDoesNotThrow(() -> service.addWatcher(watcher).get(10, TimeUnit.SECONDS));
    }
}
