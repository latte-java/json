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

  /** Emits the helpers into {@code module}'s {@code .internal} and {@code .json} packages once; later calls no-op. */
  public void emit(ModuleElement module) {
    if (emitted || module == null || module.isUnnamed()) {
      return;
    }
    // Latch before emitting: as in the original, a mid-loop failure still reports its error but does not retry.
    emitted = true;

    String internalPackage = module.getQualifiedName() + ".internal";
    String publicPackage = module.getQualifiedName() + ".json";

    for (String helper : PUBLIC_HELPERS) {
      if (!emitOne(helper, publicPackage, List.of())) {
        return;
      }
    }
    for (String helper : INTERNAL_HELPERS) {
      if (!emitOne(helper, internalPackage, publicImportsFor(helper, publicPackage))) {
        return;
      }
    }
  }

  /** Returns the {@code <module>.json} imports {@code helper}'s source needs, based on which public types it names. */
  private List<String> publicImportsFor(String helper, String publicPackage) {
    String body = readHelper(helper);
    if (body == null) {
      return List.of();
    }
    List<String> imports = new ArrayList<>();
    for (String publicHelper : PUBLIC_HELPERS) {
      if (Pattern.compile("\\b" + Pattern.quote(publicHelper) + "\\b").matcher(body).find()) {
        imports.add(publicPackage + "." + publicHelper);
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

  /** Rewrites {@code helper}'s package to {@code pkg}, appends {@code imports}, and writes it. False on failure. */
  private boolean emitOne(String helper, String pkg, List<String> imports) {
    String body = readHelper(helper);
    if (body == null) {
      return false;
    }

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
