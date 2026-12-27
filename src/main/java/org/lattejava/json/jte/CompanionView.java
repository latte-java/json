/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.jte;

import module java.base;

/**
 * Top-level template model for one generated {@code <Type>JSON} companion. Carries the fixed scaffolding facts plus the
 * {@link Component} list the JTE templates iterate. Built by {@code JSONProcessor.generateCompanion}; consumed by
 * {@code companion.jte} and its partials. Holds no code-string logic — even the default switch arm and constructor
 * argument list are assembled in the templates from {@link #strict()} and {@link #components()}.
 *
 * @author Brian Pontarelli
 */
public final class CompanionView {
  private final boolean beanConstructed;
  private final String builderFactory;
  private final String companionName;
  private final String companionPackage;
  private final List<Component> components;
  private final String discriminatorKey;
  private final String discriminatorValue;
  private final List<String> enumImports;
  private final String internalPackage;
  private final boolean omitNulls;
  private final String publicPackage;
  private final String qualifiedType;
  private final String simpleName;
  private final boolean strict;

  public CompanionView(String companionPackage, String internalPackage, String publicPackage, String qualifiedType,
                       String simpleName, String companionName, boolean omitNulls, boolean strict,
                       List<String> enumImports, List<Component> components, String discriminatorKey,
                       String discriminatorValue, boolean beanConstructed, String builderFactory) {
    this.companionPackage = companionPackage;
    this.internalPackage = internalPackage;
    this.publicPackage = publicPackage;
    this.qualifiedType = qualifiedType;
    this.simpleName = simpleName;
    this.companionName = companionName;
    this.omitNulls = omitNulls;
    this.strict = strict;
    this.enumImports = enumImports;
    this.components = components;
    this.discriminatorKey = discriminatorKey;
    this.discriminatorValue = discriminatorValue;
    this.beanConstructed = beanConstructed;
    this.builderFactory = builderFactory;
  }

  private static void addKeyMatch(Map<Integer, List<String>> byLength, String key, int field, boolean span) {
    byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
    StringBuilder match = new StringBuilder("if (head == ").append(keyWord(bytes, 0));
    for (int start = 8; start < bytes.length; start += 8) {
      match.append(" && JSONParser.keyWord(src, offset + ").append(start).append(", ")
           .append(Math.min(8, bytes.length - start)).append(") == ").append(keyWord(bytes, start));
    }
    match.append(") return ").append(span ? "JSONObserver.STRING_SPAN + " : "").append(field).append(";\n");
    byLength.computeIfAbsent(bytes.length, _ -> new ArrayList<>()).add(match.toString());
  }

  /** The literal for up to eight key bytes from {@code start}, first byte lowest, as the parser's keyWord reads them. */
  private static String keyWord(byte[] bytes, int start) {
    long word = 0;
    for (int i = start; i < Math.min(bytes.length, start + 8); i++) {
      word |= (bytes[i] & 0xFFL) << ((i - start) << 3);
    }
    return "0x" + Long.toHexString(word).toUpperCase() + "L";
  }

  /** Whether {@code finish()} constructs via a no-arg constructor + setters/fields (a JavaBean) rather than a constructor call. */
  public boolean beanConstructed() {
    return beanConstructed;
  }

  /** The name of the {@code @JSONBuilder} factory {@code finish()} builds through, or {@code ""} when there is none. */
  public String builderFactory() {
    return builderFactory;
  }

  /** The Java name of the {@code @JSONCatchAll} component, or {@code ""} when the type has none. */
  public String catchAll() {
    return components.stream().filter(Component::isCatchAll).findFirst().map(Component::name).orElse("");
  }

  /** The serialize read-accessor of the catch-all member (e.g. {@code extras()}/{@code getExtras()}), or {@code ""}. */
  public String catchAllRead() {
    return components.stream().filter(Component::isCatchAll).findFirst().map(Component::read).orElse("");
  }

  public List<Component> collectionComponents() {
    return components.stream().filter(c -> c.type().isCollection() && !c.isCatchAll()).toList();
  }

  public String companionName() {
    return companionName;
  }

  public String companionPackage() {
    return companionPackage;
  }

  public List<Component> components() {
    return components;
  }

  public String discriminatorKey() {
    return discriminatorKey;
  }

  public String discriminatorValue() {
    return discriminatorValue;
  }

  public List<String> enumImports() {
    return enumImports;
  }

  /**
   * Whether any non-catch-all member holds arbitrary JSON — a dynamic {@code Map<String, Object>} or an {@code Object}
   * (gates the {@code Any*Observer} imports).
   */
  public boolean hasDynamicValue() {
    return components.stream().anyMatch(c -> c.type().isDynamicMap() || c.type().isObject());
  }

  /** Whether any member uses a typed collection plan (a non-dynamic-map collection member). */
  public boolean hasPlan() {
    return components.stream().anyMatch(c -> c.type().isCollection() && !c.isCatchAll() && !c.type().isDynamicMap());
  }

  public String internalPackage() {
    return internalPackage;
  }

  /**
   * Whether a member is always written before {@code component} in the same object, so its key can carry the comma.
   * That holds after the discriminator, after any primitive member, and after any member at all when nulls are
   * written.
   *
   * @param component A serialized member of this type.
   * @return Whether the member can never be the first one written.
   */
  public boolean keyFollows(Component component) {
    boolean written = !discriminatorKey.isEmpty();
    for (Component c : typedComponents()) {
      if (c == component) {
        return written;
      }
      if (c.serialize()) {
        written |= !omitNulls || c.type().isPrimitive();
      }
    }
    return written;
  }

  public boolean omitNulls() {
    return omitNulls;
  }

  /** The consumer's exportable {@code <module>.json} package, which holds {@code JSONParserConfig}. */
  public String publicPackage() {
    return publicPackage;
  }

  public String qualifiedType() {
    return qualifiedType;
  }

  /** The Java name of the {@code @JSONRaw} component, or {@code ""} when the type has none. */
  public String raw() {
    return components.stream().filter(Component::isRaw).findFirst().map(Component::name).orElse("");
  }

  public String simpleName() {
    return simpleName;
  }

  public boolean strict() {
    return strict;
  }

  /**
   * The components that participate in typed serialize/deserialize codegen — everything except the catch-all and the
   * {@code @JSONRaw} member, neither of which owns a wire key.
   */
  /**
   * The statements of the generated {@code field(byte[], int, int)} that precede its {@code return -1}. A key is
   * matched by its length and then by comparing its bytes eight at a time against constants worked out here, so a
   * match costs one or two long comparisons and never a call into {@code Arrays}.
   */
  public String fieldMatcher() {
    Map<Integer, List<String>> byLength = new TreeMap<>();
    List<Component> typed = typedComponents();
    for (int i = 0; i < typed.size(); i++) {
      if (typed.get(i).deserialize()) {
        addKeyMatch(byLength, typed.get(i).wireKey(), i, typed.get(i).isStringSpan());
      }
    }
    if (!discriminatorKey.isEmpty()) {
      addKeyMatch(byLength, discriminatorKey, typed.size(), false);
    }
    if (byLength.isEmpty()) {
      return "";
    }

    StringBuilder out = new StringBuilder("switch (length) {\n");
    byLength.forEach((length, matches) -> {
      out.append("case ").append(length).append(" -> {\n")
         .append("long head = JSONParser.keyWord(src, offset, ").append(Math.min(length, 8)).append(");\n");
      matches.forEach(out::append);
      out.append("}\n");
    });
    return out.append("default -> {\n}\n}").toString();
  }

  public List<Component> typedComponents() {
    return components.stream().filter(c -> !c.isCatchAll() && !c.isRaw()).toList();
  }
}
