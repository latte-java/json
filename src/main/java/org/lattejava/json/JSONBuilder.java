/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * Marks the public static no-argument factory method that returns a builder for an immutable, non-record class, for
 * example {@code public static Builder builder()}. The annotation processor deserializes through that builder instead
 * of a constructor.
 * <p>
 * Every public instance method of the builder that takes one parameter and returns the builder is a member. The method
 * name is the member name, the parameter type is the member type, and {@link JSONField @JSONField},
 * {@link JSONCatchAll @JSONCatchAll} or {@link JSONRaw @JSONRaw} on the method configures it, exactly as on a bean
 * setter. The member is serialized through the class's matching {@code getFoo()}, {@code isFoo()}, or {@code foo()}
 * accessor or public field. A method with no such reader is a compile error until it is marked
 * {@code @JSONField(writeOnly = true)}, or {@code @JSONField(ignore = true)} when it is not a JSON member at all.
 * <p>
 * The builder must declare a public no-argument {@code build()} returning the class. Every deserialized member method is
 * called exactly once, with {@code null} (or the primitive default) for a key the document omits or sets to {@code null}, so
 * the result reflects the document alone, as it does for a {@code @JSONConstructor}: a value the builder would
 * otherwise default is cleared, and a value written with nulls omitted reads back unchanged. Exceptions a builder
 * method or {@code build()} throws propagate to the caller unchanged, so the class's own validation and exception
 * types apply to parsed input.
 * <p>
 * A method marked {@code @JSONField(readOnly = true)} is serialized but never deserialized, so it is not called and
 * whatever the builder defaults stands, as for a read-only bean setter.
 *
 * @author Daniel DeGroff
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.METHOD)
public @interface JSONBuilder {
}
