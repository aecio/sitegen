package com.aeciosantos.sitegen.renderer;

import com.aeciosantos.sitegen.Context;
import com.github.mustachejava.DefaultMustacheFactory;
import com.github.mustachejava.Mustache;
import com.github.mustachejava.MustacheFactory;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class MustacheRenderer {

  private static final String EXTENSION = ".mustache";

  private final Path templatesPath;

  /**
   * @param templatesPath folder used to resolve partials, e.g., {@code {{> sidebar}}} includes the
   *     file {@code <templatesPath>/sidebar.mustache}.
   */
  public MustacheRenderer(Path templatesPath) {
    this.templatesPath = templatesPath;
  }

  public void renderToFile(Context context, String template, Path outputFile) throws IOException {
    Writer writer = new OutputStreamWriter(new FileOutputStream(outputFile.toString()));
    renderMustache(context, template, writer);
  }

  public String renderToString(Context context, String template) throws IOException {
    StringWriter contentWriter = new StringWriter();
    renderMustache(context, template, contentWriter);
    return contentWriter.toString();
  }

  private void renderMustache(Context context, String template, Writer writer) throws IOException {
    // A new factory is created for each render so that changes to partials are always picked up
    // (the factory caches compiled templates).
    MustacheFactory mf =
        new DefaultMustacheFactory(this::readPartial) {
          @Override
          public String resolvePartialPath(String dir, String name, String extension) {
            // Partial names are always relative to the templates folder, regardless of the
            // folder of the template that includes them.
            return name;
          }
        };
    Mustache mustache = mf.compile(new StringReader(template), "page" + EXTENSION);
    mustache.execute(writer, context);
    writer.flush();
  }

  /** Returns a reader for the partial with the given name, or null if it doesn't exist. */
  private Reader readPartial(String name) {
    if (name.startsWith("/")) {
      name = name.substring(1);
    }
    Path file = templatesPath.resolve(name);
    if (!Files.isRegularFile(file) && !name.endsWith(EXTENSION)) {
      file = templatesPath.resolve(name + EXTENSION);
    }
    if (!Files.isRegularFile(file)) {
      return null;
    }
    try {
      return Files.newBufferedReader(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to read partial template: " + file, e);
    }
  }
}
