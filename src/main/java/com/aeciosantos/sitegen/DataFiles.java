package com.aeciosantos.sitegen;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Loads the data files (YAML or JSON) from the data folder. Each file is made available to
 * templates as {@code data.<filename-without-extension>}, e.g., the contents of {@code
 * src/data/publications.yml} can be accessed using {@code data.publications}.
 */
public class DataFiles {

  private static final ObjectMapper yaml = new ObjectMapper(new YAMLFactory());
  private static final ObjectMapper json = new ObjectMapper();

  public static Map<String, Object> load(Path dataPath) throws IOException {
    Map<String, Object> data = new LinkedHashMap<>();
    if (!Files.isDirectory(dataPath)) {
      return data;
    }
    List<Path> files;
    try (Stream<Path> stream = Files.list(dataPath)) {
      files = stream.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
    }
    for (Path file : files) {
      String filename = file.getFileName().toString();
      int dot = filename.lastIndexOf('.');
      if (dot <= 0) {
        continue;
      }
      String name = filename.substring(0, dot);
      String extension = filename.substring(dot + 1).toLowerCase();
      ObjectMapper mapper;
      if (extension.equals("yml") || extension.equals("yaml")) {
        mapper = yaml;
      } else if (extension.equals("json")) {
        mapper = json;
      } else {
        continue;
      }
      if (data.containsKey(name)) {
        throw new IOException("Duplicate data file name: " + name + " (" + file + ")");
      }
      System.out.println("Loading data file: " + file);
      try {
        data.put(name, mapper.readValue(file.toFile(), Object.class));
      } catch (IOException e) {
        throw new IOException("Failed to parse data file: " + file + "\n" + e.getMessage(), e);
      }
    }
    return data;
  }
}
