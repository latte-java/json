/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.processor;

import module java.base;
import module java.compiler;

import org.lattejava.json.JSONCatchAll;
import org.lattejava.json.JSONField;
import org.lattejava.json.JSONRaw;
import org.lattejava.json.NamingStrategies;
import org.lattejava.json.jte.TypeView;

/** Validates an {@code @JSON} class: a JavaBean, a {@code @JSONBuilder} class, or a {@code @JSONConstructor} class. */
public final class ClassValidator extends AbstractValidator {
  private final ClassMemberDiscovery members;

  public ClassValidator(ProcessingEnvironment processingEnv, ClassMemberDiscovery members) {
    super(processingEnv);
    this.members = members;
  }

  public boolean validate(TypeElement type) {
    boolean ok = members.isBean(type) ? validateBean(type)
        : members.jsonBuilders(type).isEmpty() ? validateClass(type) : validateBuilder(type);
    return ok && requireDiscriminatorInterface(type);
  }

  private boolean validateBean(TypeElement type) {
    boolean hasNoArg = javax.lang.model.util.ElementFilter.constructorsIn(type.getEnclosedElements()).stream()
        .anyMatch(c -> c.getParameters().isEmpty()
            && c.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC));
    if (!hasNoArg) {
      error(type, "@JSON class [" + type.getQualifiedName()
          + "] requires a public no-arg constructor, or a @JSONConstructor");
      return false;
    }
    return validateProperties(type, members.discoverProperties(type));
  }

  private boolean validateBuilder(TypeElement type) {
    List<ExecutableElement> factories = members.jsonBuilders(type);
    if (factories.size() > 1 || !members.jsonConstructors(type).isEmpty()) {
      error(type, "@JSON class [" + type.getQualifiedName() + "] declares more than one @JSONBuilder or "
          + "@JSONConstructor; exactly one is allowed");
      return false;
    }
    ExecutableElement factory = factories.getFirst();
    var mods = factory.getModifiers();
    TypeMirror returned = factory.getReturnType();
    TypeElement builder = returned.getKind() == javax.lang.model.type.TypeKind.DECLARED ? ProcessorFacts.asTypeElement(returned) : null;
    if (!mods.contains(javax.lang.model.element.Modifier.PUBLIC) || !mods.contains(javax.lang.model.element.Modifier.STATIC)
        || !factory.getParameters().isEmpty() || builder == null) {
      error(factory, "@JSONBuilder on [" + type.getQualifiedName() + "] must be a public static no-argument method "
          + "returning the builder; the generated companion calls it from a separate package");
      return false;
    }
    if (!builder.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)) {
      error(factory, "@JSONBuilder on [" + type.getQualifiedName() + "] returns [" + builder.getQualifiedName()
          + "], which must be public; the generated companion calls its methods from a separate package");
      return false;
    }
    var types = processingEnv.getTypeUtils();
    boolean hasBuild = javax.lang.model.util.ElementFilter.methodsIn(builder.getEnclosedElements()).stream()
        .anyMatch(m -> m.getSimpleName().contentEquals("build") && m.getParameters().isEmpty()
            && m.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)
            && types.isSameType(types.erasure(m.getReturnType()), types.erasure(type.asType())));
    if (!hasBuild) {
      error(factory, "builder [" + builder.getQualifiedName() + "] must declare a public no-argument build() returning ["
          + type.getQualifiedName() + "]");
      return false;
    }

    List<ClassMemberDiscovery.BeanProperty> properties = members.discoverProperties(type);
    boolean ok = true;
    for (ExecutableElement m : javax.lang.model.util.ElementFilter.methodsIn(builder.getEnclosedElements())) {
      JSONField policy = m.getAnnotation(JSONField.class);
      boolean annotated = policy != null || m.getAnnotation(JSONCatchAll.class) != null || m.getAnnotation(JSONRaw.class) != null;
      if (annotated && (policy == null || !policy.ignore()) && properties.stream().noneMatch(p -> p.at().equals(m))) {
        error(m, "builder method [" + m.getSimpleName() + "] on [" + builder.getQualifiedName() + "] is annotated as a JSON "
            + "member but is not a public single-argument method returning the builder");
        ok = false;
      }
    }

    for (ClassMemberDiscovery.BeanProperty p : properties) {
      JSONField policy = p.field() == null ? null : p.field().getAnnotation(JSONField.class);
      if (p.raw() == null && p.read().isEmpty() && (policy == null || !policy.writeOnly())) {
        error(p.at(), "no usable reader for builder method [" + p.name() + "] on [" + type.getQualifiedName()
            + "]; add a getFoo()/isFoo()/foo()/public field, or mark the method @JSONField(writeOnly = true) or "
            + "@JSONField(ignore = true)");
        ok = false;
      }
    }

    return ok && validateProperties(type, properties);
  }

  private boolean validateClass(TypeElement type) {
    // Only reached for a class WITH @JSONConstructor; a no-@JSONConstructor class is a bean (validateBean).
    List<ExecutableElement> ctors = members.jsonConstructors(type);
    if (ctors.size() > 1) {
      error(type, "@JSON class [" + type.getQualifiedName()
          + "] has [" + ctors.size() + "] @JSONConstructor constructors; exactly one is allowed");
      return false;
    }
    ExecutableElement ctor = ctors.getFirst();
    if (!ctor.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)) {
      error(ctor, "@JSONConstructor on [" + type.getQualifiedName()
          + "] must be public; the generated companion calls it from a separate package");
      return false;
    }
    List<? extends VariableElement> params = ctor.getParameters();
    boolean ok = validateMembers(type, params);
    for (VariableElement p : params) {
      JSONField pf = p.getAnnotation(JSONField.class);
      // Mirrors Component.serialize() (!ignore && !writeOnly); no Component is built yet at validation time.
      boolean serialized = pf == null || (!pf.ignore() && !pf.writeOnly());
      if (serialized && p.getAnnotation(JSONCatchAll.class) == null && p.getAnnotation(JSONRaw.class) == null
          && members.resolveRead(type, p).isEmpty()) {
        error(p, "no usable reader for member [" + p.getSimpleName() + "] on [" + type.getQualifiedName()
            + "]; add a getFoo()/isFoo()/foo()/public field, or mark the parameter @JSONField(writeOnly = true)");
        ok = false;
      }
    }
    return ok;
  }

  /** Validates the resolved properties of a JavaBean or of a {@code @JSONBuilder} class. */
  private boolean validateProperties(TypeElement type, List<ClassMemberDiscovery.BeanProperty> properties) {
    if (properties.isEmpty()) {
      error(type, "@JSON class [" + type.getQualifiedName() + "] has no serializable properties");
      return false;
    }
    boolean ok = true;
    Map<String, String> wireKeys = new HashMap<>();
    int catchAllCount = 0;
    int rawCount = 0;
    for (ClassMemberDiscovery.BeanProperty p : properties) {
      if (p.read().isEmpty() && p.write().isEmpty()) {
        error(p.at(), "member [" + p.name() + "] on [" + type.getQualifiedName()
            + "] has neither a usable reader nor writer; add a getter/setter/public field");
        ok = false;
        continue;
      }
      TypeView mt = new TypeView(processingEnv, p.type());
      JSONField policy = p.config() == null ? null : p.config().getAnnotation(JSONField.class);
      boolean isCatchAll = p.config() != null && p.config().getAnnotation(JSONCatchAll.class) != null;
      if (isCatchAll) {
        catchAllCount++;
        if (!mt.isMap() || mt.key() == null || !mt.key().name().equals("java.lang.String")
            || mt.value() == null || !mt.value().name().equals("java.lang.Object")) {
          error(p.at(), "@JSONCatchAll member [" + p.name() + "] must be of type Map<String, Object>");
          ok = false;
        }
        if (policy != null) {
          error(p.at(), "@JSONCatchAll member [" + p.name() + "] cannot also be annotated @JSONField");
          ok = false;
        }
        if (p.raw() != null) {
          error(p.at(), "@JSONRaw member [" + p.name() + "] cannot also be annotated @JSONCatchAll");
          ok = false;
        }
        continue;
      }
      // p.raw()/p.catchAll()/p.field() are resolved independently across every candidate element (field, getter,
      // isGetter, setter), unlike p.config() above which stops at the first annotated candidate. That independence
      // is what catches a conflict even when @JSONRaw and @JSONCatchAll/@JSONField sit on different physical
      // elements of the same property (e.g. @JSONCatchAll on the field, @JSONRaw on the getter) — p.config() alone
      // would only ever see one of the two annotations.
      boolean isRaw = p.raw() != null;
      if (isRaw) {
        rawCount++;
        if (!mt.isString()) {
          error(p.at(), "@JSONRaw member [" + p.name() + "] must be of type String but found [" + mt.name() + "]");
          ok = false;
        }
        if (p.field() != null) {
          error(p.at(), "@JSONRaw member [" + p.name() + "] cannot also be annotated @JSONField");
          ok = false;
        }
        if (p.catchAll() != null) {
          error(p.at(), "@JSONRaw member [" + p.name() + "] cannot also be annotated @JSONCatchAll");
          ok = false;
        }
        if (p.write().isEmpty()) {
          error(p.at(), "@JSONRaw member [" + p.name() + "] on [" + type.getQualifiedName()
              + "] has no usable writer; add a setter or make the field public");
          ok = false;
        }
        continue;
      }
      boolean ignore = policy != null && policy.ignore();
      boolean serialized = !ignore && !(policy != null && policy.writeOnly()) && !p.read().isEmpty();
      boolean deserialized = !ignore && !(policy != null && policy.readOnly()) && !p.write().isEmpty();
      if (!ignore && !serialized && !deserialized) {
        error(p.at(), "@JSONField direction on member [" + p.name() + "] on [" + type.getQualifiedName()
            + "] leaves it neither serialized nor deserialized (writeOnly with no setter, or readOnly with no getter)");
        ok = false;
        continue;
      }
      String wireKey = policy != null && !policy.name().isEmpty() ? policy.name()
          : NamingStrategies.apply(ProcessorFacts.naming(type), p.name());
      if (wireKey.chars().anyMatch(ch -> ch == '"' || ch == '\\' || ch < 0x20)) {
        error(p.at(), "JSON key [" + wireKey + "] for member [" + p.name()
            + "] contains an invalid character (quote, backslash, or control character)");
        ok = false;
        continue;
      }
      String prior = wireKeys.put(wireKey, p.name());
      if (prior != null) {
        error(p.at(), "duplicate JSON key [" + wireKey + "] on members [" + prior + "] and [" + p.name() + "]");
        ok = false;
      }
      if (policy != null && !validatePolicy(p.at(), p.name(), policy, mt)) {
        ok = false;
        continue;
      }
      if (!validateType(p.at(), p.name(), mt, policy != null && policy.asString(),
          policy != null && policy.asNumber(), new Direction(serialized, deserialized))) {
        ok = false;
      }
    }
    if (catchAllCount > 1) {
      error(type, "type [" + type.getQualifiedName() + "] declares [" + catchAllCount
          + "] @JSONCatchAll members; at most one is allowed");
      ok = false;
    }
    if (rawCount > 1) {
      error(type, "type [" + type.getQualifiedName() + "] declares [" + rawCount
          + "] @JSONRaw members; at most one is allowed");
      ok = false;
    }
    return ok;
  }
}
