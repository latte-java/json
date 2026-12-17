/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.jte;

import module java.base;
import module java.compiler;

import javax.lang.model.type.TypeKind;

import org.lattejava.json.JSON;
import org.lattejava.json.JSONTypeInfo;

/**
 * Template-facing facts about one declared type — the "type part" of companion generation. Exposes only what the JTE
 * templates cannot compute themselves: the things that require the processing environment ({@code Types}/{@code
 * Elements}) and a handful of category predicates. It deliberately holds <em>no</em> code-string construction — every
 * serializer/observer expression is assembled in the templates from these facts.
 *
 * @author Brian Pontarelli
 */
public final class TypeView {
  private static final Set<String> NUMERIC = Set.of(
      "byte", "short", "int", "long", "float", "double",
      "java.lang.Byte", "java.lang.Short", "java.lang.Integer", "java.lang.Long",
      "java.lang.Float", "java.lang.Double", "java.math.BigInteger", "java.math.BigDecimal");
  private final ProcessingEnvironment processingEnv;
  private final TypeMirror type;

  public TypeView(ProcessingEnvironment processingEnv, TypeMirror type) {
    this.processingEnv = processingEnv;
    this.type = type;
  }

  /**
   * The reference form to write for this type in generated source: for a collection, the full generic
   * declaration built recursively (e.g. {@code Map<String, List<demo.Product>>}); for a type with a
   * generated companion (a nested {@code @JSON} record/class or a polymorphic {@code @JSON} interface),
   * the fully-qualified name, so no import is needed and same-simple-name collisions cannot occur; else
   * the simple name. A string- or number-convertible type is fully qualified for the same reason — it is an arbitrary
   * user type the companion has no import for.
   */
  public String decl() {
    if (isMap()) {
      return "Map<" + key().decl() + ", " + value().decl() + ">";
    }
    if (isCollection()) {
      return kind() + "<" + element().decl() + ">";
    }
    return hasCompanion() || isStringConvertible() || isNumberConvertible() ? name() : simpleName();
  }

  public TypeView element() {
    return arg(0);
  }

  /**
   * Whether this type has a generated {@code <X>JSON} companion to dispatch to — a nested {@code @JSON} record
   * (an object companion) or a polymorphic {@code @JSON} sealed interface (a {@code JSONPolymorphicObserver}). Both
   * are serialized via {@code <X>JSON.toJSON} and deserialized by returning {@code new <X>JSON()} from a
   * {@code beginObject}.
   */
  public boolean hasCompanion() {
    return isNested() || isPolymorphic();
  }

  /**
   * Whether this type or one of its supertypes below {@code java.lang.Object} declares a no-arg {@code toString()}.
   * This is the serialize half of the string-convertible contract: it rules out the inherited
   * {@code Object.toString()}, whose {@code demo.Foo@1a2b3c} form is never a JSON representation. It cannot rule out
   * a <em>record's</em> compiler-generated {@code toString()} ({@code Foo[a=1, b=2]}) — that method is
   * indistinguishable from a hand-written one through the {@code Elements} API, especially for a type read from a
   * compiled dependency.
   */
  public boolean hasDeclaredToString() {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    Element current = ((javax.lang.model.type.DeclaredType) type).asElement();
    while (current instanceof TypeElement te && !te.getQualifiedName().contentEquals("java.lang.Object")) {
      boolean declares = javax.lang.model.util.ElementFilter.methodsIn(te.getEnclosedElements()).stream()
          .anyMatch(m -> m.getSimpleName().contentEquals("toString") && m.getParameters().isEmpty());
      if (declares) {
        return true;
      }
      TypeMirror superclass = te.getSuperclass();
      current = superclass.getKind() == TypeKind.DECLARED
          ? ((javax.lang.model.type.DeclaredType) superclass).asElement() : null;
    }
    return false;
  }

  /**
   * Whether this type declares a public constructor taking exactly one {@code String} — the deserialize half of the
   * string-convertible contract. Constructors survive into the class file, so this holds for a type from a compiled
   * dependency just as it does for one being compiled.
   */
  public boolean hasStringConstructor() {
    return hasConstructor("java.lang.String");
  }

  /**
   * Whether this type declares {@code public static T of(String)} — the alternative deserialize half of the
   * string-convertible contract, for a type that cannot offer a constructor at all. An interface with an interning
   * factory is the motivating case: {@code Algorithm.of("RS256")} returns a shared constant, and {@code Algorithm}
   * being an interface means {@link #hasStringConstructor()} can never hold for it.
   *
   * <p>The name {@code of} is fixed rather than configurable because the two templates that emit this call
   * ({@code planLeaf}, {@code planKeyReader}) receive only a type, not the member carrying the
   * {@code @JSONField(asString)} opt-in, so a per-member factory name has nowhere to travel. Fixing the name is not
   * auto-detection: like the constructor half, it is only ever reached for a member that explicitly opted in.
   */
  public boolean hasStringFactory() {
    return hasFactory("java.lang.String");
  }

  public boolean isBool() {
    String n = name();
    return n.equals("boolean") || n.equals("java.lang.Boolean");
  }

  public boolean isCollection() {
    return !kind().isEmpty();
  }

  /**
   * Whether this type is a dynamic map — {@code Map<String, Object>} — whose values are arbitrary JSON captured at
   * their natural Java shapes. Read through {@code AnyObjectObserver}, written through {@code JSONWriter.any}.
   */
  public boolean isDynamicMap() {
    return isMap() && key() != null && key().isString() && value() != null && value().isObject();
  }

  public boolean isEnum() {
    return type.getKind() == TypeKind.DECLARED
        && ((javax.lang.model.type.DeclaredType) type).asElement().getKind() == ElementKind.ENUM;
  }

  public boolean isList() {
    return kind().equals("List");
  }

  public boolean isMap() {
    return kind().equals("Map");
  }

  /**
   * Whether this type is a record or class annotated with {@code @JSON} — a nested type the processor can recurse into.
   * Note: {@code @JSON} is {@code SOURCE}-retained, so a type from a compiled dependency reports {@code false} here and
   * is rejected as un-annotated, which is also the cross-module restriction.
   */
  public boolean isNested() {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    Element element = ((javax.lang.model.type.DeclaredType) type).asElement();
    return (element.getKind() == ElementKind.RECORD || element.getKind() == ElementKind.CLASS)
        && element.getAnnotation(JSON.class) != null;
  }

  /**
   * Whether this type is an arbitrary user type carried on the wire as a JSON integer — the
   * {@code @JSONField(asNumber)} shape: a numeric factory or constructor, or a numeric accessor. Like
   * {@link #isStringConvertible()} it is purely structural and only decides how the type is named in generated source;
   * the templates read the opt-in from {@code Component.asNumber()}, and {@code AbstractValidator} enforces it.
   */
  public boolean isNumberConvertible() {
    if (isPrimitive() || isCollection() || isObject() || isNumeric() || isBool() || isStringForm() || hasCompanion()) {
      return false;
    }
    return numberFactoryParameter() != null || numberConstructorParameter() != null || numberAccessor() != null;
  }

  public boolean isNumeric() {
    return NUMERIC.contains(name());
  }

  /** Whether this type is exactly {@code java.lang.Object}. */
  public boolean isObject() {
    return name().equals("java.lang.Object");
  }

  /**
   * Whether this type is a polymorphic {@code @JSON} hierarchy: an interface carrying both {@code @JSON} and
   * {@code @JSONTypeInfo}. Its companion is a {@code JSONPolymorphicObserver}.
   */
  public boolean isPolymorphic() {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    Element element = ((javax.lang.model.type.DeclaredType) type).asElement();
    return element.getKind() == ElementKind.INTERFACE
        && element.getAnnotation(JSON.class) != null
        && element.getAnnotation(JSONTypeInfo.class) != null;
  }

  public boolean isPrimitive() {
    return type.getKind().isPrimitive();
  }

  /**
   * Whether this type is a record (annotated or not) — used to give a precise "not @JSON-annotated" diagnostic.
   */
  public boolean isRecord() {
    return type.getKind() == TypeKind.DECLARED
        && ((javax.lang.model.type.DeclaredType) type).asElement().getKind() == ElementKind.RECORD;
  }

  public boolean isSet() {
    return kind().equals("Set");
  }

  public boolean isString() {
    return name().equals("java.lang.String");
  }

  /**
   * Whether this type is carried on the wire as a JSON string: an enum, {@code String}, {@code UUID}, or a
   * {@code java.time} type. These are exactly the legal {@code Map} key types and the {@code string(...)} observer
   * targets.
   */
  public boolean isStringForm() {
    return isEnum() || isString() || name().equals("java.util.UUID") || name().startsWith("java.time.");
  }

  /**
   * Whether this type is an arbitrary user type carried on the wire as a JSON string via a public single-{@code
   * String} constructor plus a declared {@code toString()} — the {@code @JSONField(asString)} shape. Deliberately
   * <em>not</em> folded into {@link #isStringForm()}: that predicate also decides which types are legal {@code Map}
   * keys, and widening it would make {@code Map<Version, X>} legal as a side effect.
   * <p>
   * This test is purely structural — it does not see the {@code @JSONField(asString)} opt-in, which lives on the
   * member rather than the type. That is safe for the templates because validation runs first and rejects any member
   * whose type is unsupported without the opt-in, so by codegen time a string-convertible member type is
   * necessarily one that opted in — or one that opted into {@code asNumber} instead, which is why the observer's
   * string arm also checks {@code Component.asNumber()}. It is <em>not</em> safe as a validation input:
   * {@code AbstractValidator} must check the annotation, or this would become the auto-detection the opt-in exists to
   * avoid.
   * <p>
   * Only <em>one</em> half is required here, deliberately. The per-direction requirement is enforced by
   * {@code AbstractValidator.validateStringConvertible}, and every template arm is already gated on
   * {@code Component.serialize()}/{@code deserialize()}, so a missing half is never referenced by generated code.
   * Requiring both would put this out of step with that validator and silently drop the arm for a member whose
   * type legitimately has only the half it uses — a {@code writeOnly} member with no {@code toString()}, say.
   */
  public boolean isStringConvertible() {
    if (isPrimitive() || isCollection() || isObject() || isNumeric() || isBool() || isStringForm() || hasCompanion()) {
      return false;
    }
    return hasStringConstructor() || hasStringFactory() || hasDeclaredToString();
  }

  public TypeView key() {
    return arg(0);
  }

  /**
   * "List" | "Set" | "Map" for a {@code java.util} collection, else the empty string (templates branch on this).
   */
  public String kind() {
    if (type.getKind() != TypeKind.DECLARED) {
      return "";
    }
    return switch (processingEnv.getTypeUtils().erasure(type).toString()) {
      case "java.util.List" -> "List";
      case "java.util.Map" -> "Map";
      case "java.util.Set" -> "Set";
      default -> "";
    };
  }

  /**
   * The type's fully-qualified name (e.g. {@code java.lang.String}, {@code int}, {@code java.util.List<...>}).
   */
  public String name() {
    return type.toString();
  }

  /**
   * The fully-qualified name of the generated companion for this type, e.g. {@code demo.internal.AddressJSON} (a nested
   * record's object companion) or {@code demo.internal.PetJSON} (a polymorphic interface's dispatcher). Only meaningful
   * when {@link #hasCompanion()} is true.
   */
  public String nestedCompanion() {
    Element element = ((javax.lang.model.type.DeclaredType) type).asElement();
    String pkg = processingEnv.getElementUtils().getPackageOf(element).getQualifiedName().toString();
    return (pkg.isEmpty() ? "internal" : pkg + ".internal") + "." + simpleName() + "JSON";
  }

  /**
   * The write half of the number-convertible contract: {@code "longValue"} or {@code "intValue"}, whichever public,
   * non-static, no-arg method returning that primitive this type has or inherits ({@code longValue} if both), else
   * {@code null}. These are the names {@link Number} uses, so a {@code Number} subclass satisfies it as declared.
   */
  public String numberAccessor() {
    if (type.getKind() != TypeKind.DECLARED) {
      return null;
    }
    TypeElement element = (TypeElement) ((javax.lang.model.type.DeclaredType) type).asElement();
    var methods = javax.lang.model.util.ElementFilter.methodsIn(processingEnv.getElementUtils().getAllMembers(element));
    for (String[] candidate : new String[][]{{"longValue", "long"}, {"intValue", "int"}}) {
      boolean declared = methods.stream()
          .anyMatch(m -> m.getSimpleName().contentEquals(candidate[0])
              && m.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)
              && !m.getModifiers().contains(javax.lang.model.element.Modifier.STATIC)
              && m.getParameters().isEmpty()
              && m.getReturnType().toString().equals(candidate[1]));
      if (declared) {
        return candidate[0];
      }
    }
    return null;
  }

  /**
   * The parameter type of this type's public single-{@code long} or single-{@code int} constructor ({@code "long"} if
   * both), else {@code null}. The fallback read half of the number-convertible contract.
   */
  public String numberConstructorParameter() {
    return hasConstructor("long") ? "long" : hasConstructor("int") ? "int" : null;
  }

  /**
   * The parameter type of this type's {@code public static T of(long)} or {@code of(int)} ({@code "long"} if both),
   * else {@code null}. The preferred read half of the number-convertible contract: a factory can return a shared
   * constant, which an interning type relies on.
   */
  public String numberFactoryParameter() {
    return hasFactory("long") ? "long" : hasFactory("int") ? "int" : null;
  }

  /**
   * The last dot-segment of {@link #name()} — the {@code import module java.base}-visible simple name for every
   * supported scalar/enum type ({@code java.math.BigDecimal} to {@code BigDecimal}, {@code int} to {@code int}).
   */
  public String simpleName() {
    String n = name();
    int dot = n.lastIndexOf('.');
    return dot < 0 ? n : n.substring(dot + 1);
  }

  public TypeView value() {
    return arg(1);
  }

  private TypeView arg(int i) {
    if (type.getKind() != TypeKind.DECLARED) {
      return null;
    }
    var args = ((javax.lang.model.type.DeclaredType) type).getTypeArguments();
    return i < args.size() ? new TypeView(processingEnv, args.get(i)) : null;
  }

  /** Whether this type declares a public constructor taking exactly one {@code parameterType}. */
  private boolean hasConstructor(String parameterType) {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    Element element = ((javax.lang.model.type.DeclaredType) type).asElement();
    // An abstract class can declare a public constructor, but nothing can call it.
    if (element.getModifiers().contains(javax.lang.model.element.Modifier.ABSTRACT)) {
      return false;
    }
    return javax.lang.model.util.ElementFilter.constructorsIn(element.getEnclosedElements()).stream()
        .anyMatch(c -> c.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)
            && c.getParameters().size() == 1
            && c.getParameters().getFirst().asType().toString().equals(parameterType));
  }

  /** Whether this type declares {@code public static T of(parameterType)} returning itself. */
  private boolean hasFactory(String parameterType) {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    Element element = ((javax.lang.model.type.DeclaredType) type).asElement();
    return javax.lang.model.util.ElementFilter.methodsIn(element.getEnclosedElements()).stream()
        .anyMatch(m -> m.getSimpleName().contentEquals("of")
            && m.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)
            && m.getModifiers().contains(javax.lang.model.element.Modifier.STATIC)
            && m.getParameters().size() == 1
            && m.getParameters().getFirst().asType().toString().equals(parameterType)
            && m.getReturnType().toString().equals(name()));
  }
}
