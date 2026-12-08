package me.bristermitten.mittenlib.watcher;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import me.bristermitten.mittenlib.MittenLibConsumer;
import me.bristermitten.mittenlib.util.Unit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Handles file watching operations using a native file watcher ({@link WatchService}). */
@Singleton
public class NativeFileWatcherService implements FileWatcherService {
    private final Map<Path, Set<FileWatcher>> watchers = new ConcurrentHashMap<>();
    private final Set<Path> registeredDirectories = ConcurrentHashMap.newKeySet();
    private @Nullable WatchService activeWatchService;
    private Future<Unit> ready = Unit.unitFuture();
    private final Provider<WatchService> watchServiceProvider;
    private final ExecutorService service;
    private final AtomicBoolean watching = new AtomicBoolean(false);
    private final Logger logger;

    @Inject
    NativeFileWatcherService(
            @NotNull Provider<WatchService> watchServiceProvider,
            @NotNull MittenLibConsumer consumer,
            @NotNull Logger logger) {
        this.watchServiceProvider = watchServiceProvider;
        this.logger = logger;

        service = Executors.newSingleThreadExecutor(r -> {
            final Thread thread = new Thread(r, String.format("%s MittenLib File Watcher", consumer.getName()));
            thread.setDaemon(true);
            return thread;
        });
    }

    // registration is best effort: a directory that can't be watched just doesn't hot reload
    private void registerDirectory(@NotNull WatchService watchService, @NotNull FileWatcher fileWatcher) {
        Path toWatch = fileWatcher.getWatching();
        if (!Files.isDirectory(toWatch)) {
            toWatch = toWatch.getParent();
        }
        if (toWatch == null || registeredDirectories.contains(toWatch)) {
            return;
        }
        try {
            toWatch.register(
                    watchService,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.OVERFLOW);
            registeredDirectories.add(toWatch);
        } catch (IOException | RuntimeException e) {
            logger.warning(() -> "Could not watch " + fileWatcher.getWatching() + ": " + e);
        }
    }

    @Override
    public synchronized @NotNull Future<Unit> addWatcher(@NotNull FileWatcher fileWatcher) {
        watchers.computeIfAbsent(fileWatcher.getWatching(), path -> ConcurrentHashMap.newKeySet())
                .add(fileWatcher);

        if (!watching.get()) {
            return startWatching();
        }
        // if the watch thread is still starting, it registers everything once it's ready
        if (activeWatchService != null) {
            registerDirectory(activeWatchService, fileWatcher);
        }
        return ready;
    }

    @Override
    public synchronized void removeWatcher(@NotNull FileWatcher fileWatcher) {
        final Set<FileWatcher> watcherSet = watchers.get(fileWatcher.getWatching());
        if (watcherSet != null) {
            watcherSet.remove(fileWatcher);
        }
    }

    /**
     * Start watching for file changes.
     *
     * @return A future that will be completed once the service is ready to use - some delay may be
     *     required for the thread to startup.
     * @throws IllegalStateException if the service is already watching (see {@link #isWatching()}
     */
    public @NotNull Future<Unit> startWatching() {
        if (watching.getAndSet(true)) {
            throw new IllegalStateException("Already watching");
        }

        CompletableFuture<Unit> future = new CompletableFuture<>();
        ready = future;
        service.execute(() -> run(future));

        return future;
    }

    /**
     * Returns whether the service is currently watching for file changes. Note that this may return
     * true even if the service is not currently watching, if the service is in the process of
     * starting up.
     *
     * @return whether the service is currently watching for file changes.
     * @see #startWatching()
     */
    public boolean isWatching() {
        return watching.get();
    }

    /**
     * Stop watching for file changes.
     *
     * @throws IllegalStateException if the service is not currently watching (see {@link
     *     #isWatching()}
     */
    public void stopWatching() {
        if (!watching.getAndSet(false)) {
            throw new IllegalStateException("Not watching");
        }
        service.shutdownNow();
    }

    private void run(@NotNull CompletableFuture<Unit> whenReady) {
        try (WatchService watchService = watchServiceProvider.get()) {
            synchronized (this) {
                activeWatchService = watchService;
                watchers.values().forEach(set -> set.forEach(watcher -> registerDirectory(watchService, watcher)));
            }

            whenReady.complete(Unit.UNIT);
            while (watching.get()) {
                pollEvents(watchService);
            }
        } catch (IOException | RuntimeException e) {
            // hot reloading is best effort, so configs must still load without it
            whenReady.complete(Unit.UNIT);
            logger.severe(() -> "Error watching files, they will not be reloaded: " + e);
        } catch (InterruptedException e) {
            // Handle thread interruption
            whenReady.completeExceptionally(new FileWatcherException("File watching was interrupted", e));
            logger.severe("File watching thread was interrupted");
            // Preserve the interrupt status
            Thread.currentThread().interrupt();
        }
    }

    private void pollEvents(@NotNull WatchService watchService) throws InterruptedException {
        final WatchKey key = watchService.take();
        final Path at = (Path) key.watchable();
        for (WatchEvent<?> pollEvent : key.pollEvents()) {
            if (pollEvent.kind() == StandardWatchEventKinds.OVERFLOW) {
                continue; // has no file attached
            }
            //noinspection unchecked
            WatchEvent<Path> event = (WatchEvent<Path>) pollEvent;

            final Path resolved = at.resolve(event.context()); // the file that changed
            final @Nullable Set<FileWatcher> fileWatchers = watchers.get(resolved);
            if (fileWatchers == null) {
                continue;
            }
            for (FileWatcher fileWatcher : fileWatchers) {
                fileWatcher.getOnModify().accept(event);
            }
        }
        if (!key.reset()) {
            registeredDirectories.remove(at); // deleted, so allow registering it again
        }
    }
}
