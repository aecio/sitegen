package com.aeciosantos.sitegen;

import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_DELETE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;
import static java.nio.file.StandardWatchEventKinds.OVERFLOW;

import com.aeciosantos.sitegen.Config.ConfigPaths;
import com.google.common.eventbus.EventBus;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Watches the source folders (recursively) and posts a {@link FilesChangedEvent} to the event bus
 * when files are created, modified or deleted.
 *
 * <p>Events are debounced: changes are accumulated until no new change is seen for {@link
 * #QUIET_PERIOD_MS}, and then a single event listing all affected source folders is posted. This
 * avoids several rebuilds for a single save (editors often generate multiple file system events).
 *
 * <p>Note that on macOS the JDK has no native WatchService: it polls each watched directory every
 * few seconds, so changes may take a couple of seconds to be detected.
 */
public class FileWatcherService {

  private static final long QUIET_PERIOD_MS = 300;

  private final EventBus events;
  private final List<Path> roots;
  private final Map<WatchKey, WatchedDir> keys = new HashMap<>();
  private WatchService service;

  public FileWatcherService(EventBus events, Config config) {
    this.events = events;
    ConfigPaths paths = config.getPaths();
    this.roots = List.of(paths.pages, paths.posts, paths.templates, paths.staticFiles, paths.data);
  }

  public void start() throws IOException {
    service = FileSystems.getDefault().newWatchService();
    for (Path root : roots) {
      if (Files.isDirectory(root)) {
        registerTree(root, root);
      }
    }
    Thread thread = new Thread(this::watchLoop, "sitegen-file-watcher");
    thread.start();
  }

  private void watchLoop() {
    Set<Path> changedRoots = new LinkedHashSet<>();
    while (true) {
      WatchKey key;
      try {
        if (changedRoots.isEmpty()) {
          key = service.take();
        } else {
          key = service.poll(QUIET_PERIOD_MS, TimeUnit.MILLISECONDS);
        }
      } catch (InterruptedException | ClosedWatchServiceException e) {
        return;
      }

      if (key == null) {
        // No new changes within the quiet period: notify listeners once for all changes.
        events.post(new FilesChangedEvent(changedRoots));
        changedRoots = new LinkedHashSet<>();
        continue;
      }

      try {
        processKey(key, changedRoots);
      } catch (RuntimeException e) {
        System.err.println("ERROR: Failed to process file system events: " + e.getMessage());
        e.printStackTrace();
      }
    }
  }

  private void processKey(WatchKey key, Set<Path> changedRoots) {
    WatchedDir watched = keys.get(key);
    if (watched == null) {
      key.reset();
      return;
    }
    for (WatchEvent<?> event : key.pollEvents()) {
      if (event.kind() == OVERFLOW) {
        // Events may have been lost (including creation of new directories): re-scan everything.
        changedRoots.add(watched.root());
        registerTreeSafely(watched.root(), watched.root());
        continue;
      }
      Path child = watched.dir().resolve((Path) event.context());
      if (event.kind() == ENTRY_CREATE && Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
        registerTreeSafely(watched.root(), child);
      }
      changedRoots.add(watched.root());
    }
    if (!key.reset()) {
      // directory no longer accessible (e.g., it was deleted)
      keys.remove(key);
    }
  }

  private void registerTreeSafely(Path root, Path start) {
    try {
      registerTree(root, start);
    } catch (IOException e) {
      System.err.println("WARN: Failed to watch directory " + start + ": " + e.getMessage());
    }
  }

  /** Registers the given directory and all its subdirectories with the watch service. */
  private void registerTree(Path root, Path start) throws IOException {
    Files.walkFileTree(
        start,
        new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
              throws IOException {
            WatchKey key = dir.register(service, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY);
            keys.put(key, new WatchedDir(root, dir));
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFileFailed(Path file, IOException e) {
            // e.g., file deleted while walking the tree
            return FileVisitResult.CONTINUE;
          }
        });
  }

  /**
   * A watched directory and the configured source folder (pages, posts, templates, etc.) it belongs
   * to.
   */
  private record WatchedDir(Path root, Path dir) {}

  /** Posted when files in one or more of the source folders were created, modified or deleted. */
  static class FilesChangedEvent {

    /** The configured source folders that contain changes. */
    public final Set<Path> roots;

    public FilesChangedEvent(Set<Path> roots) {
      this.roots = Set.copyOf(roots);
    }
  }
}
