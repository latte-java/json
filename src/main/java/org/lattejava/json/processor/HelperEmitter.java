/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.processor;

import module java.base;
import module java.compiler;

/**
 * Copies the canonical runtime-helper sources into a consuming module, once per compilation. Owns its state.
 *
 * <p>Helpers are split across two packages. {@link #INTERNAL_HELPERS} — the parser, writer, observers, and their
 * support types — go to {@code <module>.internal}, which a consumer is expected to leave unexported.
 * {@link #PUBLIC_HELPERS} — the configuration vocabulary a consumer may want to name in its own public API — go to
 * {@code <module>.json}, which a consumer may export. Emitting the config types this way means a consumer wrapping
 * the parser does not have to re-declare a parallel copy of them just to keep its own API free of unexported types.
 *
 * <p>Cross-package references run one way only: an internal helper may reference a public one (an import is
 * injected below), never the reverse. Keep it that way — a public helper that reaches back into
 * {@code <module>.internal} would drag an unexported type into the consumer's exported surface.
 */
public final class HelperEmitter {
  public static final List<String> INTERNAL_HELPERS = List.of(
      "AnyArrayObserver", "AnyObjectObserver", "Conversions", "JSONArrayObserver",
      "JSONObjectHandler", "JSONObserver", "JSONParser", "JSONPlan",
      "JSONPlanArrayObserver", "JSONPlanMapObserver", "JSONPolymorphicObserver",
      "JSONProcessingException", "JSONWriter", "Numbers", "SkipArrayObserver",
      "SkipObserver");
  public static final List<String> PUBLIC_HELPERS = List.of("DuplicateKeyPolicy", "JSONParserConfig");
  private boolean emitted = false;
  private final ProcessingEnvironment processingEnv;

  public HelperEmitter(ProcessingEnvironment processingEnv) {
    this.processingEnv = processingEnv;
  }

  /** The unexported package {@link #INTERNAL_HELPERS} and the generated companions are emitted into. */
  public static String internalPackage(ModuleElement module) {
    return module.getQualifiedName() + ".internal";
  }

  /** The package {@link #PUBLIC_HELPERS} are emitted into, which a consumer may {@code exports}. */
  public static String publicPackage(ModuleElement module) {
    return module.getQualifiedName() + ".json";
  }

  /** Emits the helpers into {@code module}'s {@code .internal} and {@code .json} packages once; later calls no-op. */
  public void emit(ModuleElement module) {
    if (emitted || module == null || module.isUnnamed()) {
      return;
    }
    // Latch before emitting: as in the original, a mid-loop failure still reports its error but does not retry.
    emitted = true;

    String internalPackage = internalPackage(module);
    String publicPackage = publicPackage(module);

    for (String helper : PUBLIC_HELPERS) {
      String body = readHelper(helper);
      if (body == null || !write(helper, publicPackage, List.of(), body)) {
        return;
      }
    }
    for (String helper : INTERNAL_HELPERS) {
      String body = readHelper(helper);
      if (body == null || !write(helper, internalPackage, publicImportsFor(body, publicPackage), body)) {
        return;
      }
    }
  }

  /**
   * Returns the {@code <module>.json} imports {@code body} needs, based on which public types it names. The word
   * boundaries matter: a bare substring search would see {@code JSONParserConfig} as a reference to a public helper
   * named {@code Config}, and inject an import for a type the source never mentions.
   */
  private List<String> publicImportsFor(String body, String publicPackage) {
    List<String> imports = new ArrayList<>();
    for (String helper : PUBLIC_HELPERS) {
      if (Pattern.compile("\\b" + helper + "\\b").matcher(body).find()) {
        imports.add(publicPackage + "." + helper);
      }
    }
    return imports;
  }

  private String readHelper(String helper) {
    String resource = "/org/lattejava/json/internal/" + helper + ".java";
    try (InputStream in = HelperEmitter.class.getResourceAsStream(resource)) {
      if (in == null) {
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Missing helper source resource [" + resource + "]");
        return null;
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException ioe) {
      processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed reading helper source [" + resource + "]: " + ioe.getMessage());
      return null;
    }
  }

  /** Rewrites {@code body}'s package to {@code pkg}, appends {@code imports}, and writes it. False on failure. */
  private boolean write(String helper, String pkg, List<String> imports, String body) {
    StringBuilder header = new StringBuilder("package " + pkg + ";");
    for (String imported : imports) {
      header.append("\nimport ").append(imported).append(";");
    }
    String rewritten = body.replace("package org.lattejava.json;", header.toString());

    try {
      var file = processingEnv.getFiler().createSourceFile(pkg + "." + helper);
      try (Writer w = file.openWriter()) {
        w.write(rewritten);
      }
    } catch (IOException ioe) {
      processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed writing helper [" + pkg + "." + helper + "]: " + ioe.getMessage());
      return false;
    }
    return true;
  }
}
