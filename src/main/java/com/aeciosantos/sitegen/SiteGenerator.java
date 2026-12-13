package com.aeciosantos.sitegen;

import com.aeciosantos.sitegen.Config.ConfigPaths;
import com.aeciosantos.sitegen.FileWatcherService.FilesChangedEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.commons.io.FileUtils;

public class SiteGenerator {

  private final Site site;
  private final ConfigPaths paths;
  private Templates templates;

  public SiteGenerator(Config config) {
    this.paths = config.getPaths();
    this.site = new Site(config.base_url);
    this.templates = Templates.load(paths.templates);
  }

  public void generate() throws IOException {
    System.out.println("Compiling pages...");
    processPages();

    System.out.println("Copying static folder...");
    syncStaticFiles();

    System.out.println("Compilation finished.");
  }

  public void processPages() throws IOException {
    List<Page> pages = Page.loadPages(paths.pages);
    List<Page> posts = Page.loadPages(paths.posts);
    Map<String, Object> data = DataFiles.load(paths.data);
    pages.sort(Page.DESC);
    posts.sort(Page.DESC);

    List<Page> allPages = new ArrayList<>();
    allPages.addAll(pages);
    allPages.addAll(posts);
    allPages.sort(Page.DESC);

    for (Page page : allPages) {

      Context context = new Context(this.site, page, allPages, pages, posts, data);

      String filename = page.permalink;
      if (page.permalink.endsWith("/")) {
        filename += "/index.html";
      }
      Path outputFilePath = Paths.get(paths.pagesOutput.toString(), filename);

      System.out.println("Rendering page at: " + outputFilePath.toString());
      Files.createDirectories(outputFilePath.getParent());
      templates.renderPage(context, page, outputFilePath);
    }
  }

  /**
   * Copies the static folder to the output folder, and removes files from the output folder that no
   * longer exist in the static folder.
   */
  private void syncStaticFiles() throws IOException {
    Path source = paths.staticFiles;
    Path output = paths.staticFilesOutput;
    FileUtils.copyDirectory(source.toFile(), output.toFile());

    List<Path> staleFiles;
    try (Stream<Path> files = Files.walk(output)) {
      staleFiles =
          files
              .filter(file -> !file.equals(output))
              .filter(file -> !Files.exists(source.resolve(output.relativize(file))))
              .sorted(Comparator.reverseOrder()) // delete files before their parent folders
              .toList();
    }
    for (Path file : staleFiles) {
      System.out.println("Removing deleted static file: " + file);
      Files.deleteIfExists(file);
    }
  }

  public void handleFilesChanged(FilesChangedEvent event) {
    try {
      long start = System.currentTimeMillis();
      if (event.roots.contains(paths.staticFiles)) {
        System.out.println("Static folder modified. Copying static folder...");
        syncStaticFiles();
      }
      if (event.roots.contains(paths.templates)) {
        System.out.println("Template modified. Reloading templates...");
        this.templates = Templates.load(paths.templates);
      }
      if (event.roots.contains(paths.pages)
          || event.roots.contains(paths.posts)
          || event.roots.contains(paths.templates)
          || event.roots.contains(paths.data)) {
        System.out.println("Recompiling pages...");
        processPages();
      }
      System.out.printf("Done (took %d ms).\n\n", System.currentTimeMillis() - start);
    } catch (Exception e) {
      System.err.println("ERROR: Failed to generate web site for modified files: " + e);
      e.printStackTrace();
    }
  }

  public static class Site {

    public Site(String baseUrl) {
      base_url = baseUrl;
    }

    public String base_url;
  }
}
