/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class BuilderRejectionTest {
  @Test
  public void annotatedMethodThatIsNotFluentRejected() throws Exception {
    // Use case: An annotated builder method that does not return the builder is a compile error, so a member is never
    // dropped silently.
    ClassRejectionTest.assertFailsWith("badbuilder_catchall", "builder method [extras]", "is not a public single-argument method returning the builder");
  }

  @Test
  public void annotatedMethodThatIsNotPublicRejected() throws Exception {
    // Use case: An annotated builder method the companion cannot call is a compile error naming the method.
    ClassRejectionTest.assertFailsWith("badbuilder_nonpublicmethod", "builder method [label]", "is not a public single-argument method returning the builder");
  }

  @Test
  public void annotatedMethodThatIsStaticRejected() throws Exception {
    // Use case: An annotated static method on the builder is a compile error naming the method.
    ClassRejectionTest.assertFailsWith("badbuilder_staticmethod", "builder method [label]", "is not a public single-argument method returning the builder");
  }

  @Test
  public void annotatedMethodWithTwoParametersRejected() throws Exception {
    // Use case: An annotated builder method that takes more than one argument is a compile error naming the method.
    ClassRejectionTest.assertFailsWith("badbuilder_twoargmethod", "builder method [label]", "is not a public single-argument method returning the builder");
  }

  @Test
  public void buildReturningAnotherTypeRejected() throws Exception {
    // Use case: A build() that does not return the annotated class is a compile error naming the builder.
    ClassRejectionTest.assertFailsWith("badbuilder_buildtype", "must declare a public no-argument build() returning [demo.BuildType]", "[demo.BuildType.Builder]");
  }

  @Test
  public void buildWithParametersRejected() throws Exception {
    // Use case: A build() that takes arguments is a compile error naming the builder.
    ClassRejectionTest.assertFailsWith("badbuilder_buildargs", "[demo.BuildArgs.Builder]", "must declare a public no-argument build() returning [demo.BuildArgs]");
  }

  @Test
  public void builderWithConstructorRejected() throws Exception {
    // Use case: A class that declares both a builder factory and a JSON constructor is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_withctor", "[demo.WithCtor]", "more than one @JSONBuilder or @JSONConstructor; exactly one is allowed");
  }

  @Test
  public void factoryReturningAPrimitiveRejected() throws Exception {
    // Use case: A builder factory that does not return a class is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_factoryprimitive", "@JSONBuilder on [demo.FactoryPrimitive]", "must be a public static no-argument method");
  }

  @Test
  public void factoryWithParametersRejected() throws Exception {
    // Use case: A builder factory that takes arguments is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_factoryargs", "@JSONBuilder on [demo.FactoryArgs]", "must be a public static no-argument method");
  }

  @Test
  public void memberWithNoReaderRejected() throws Exception {
    // Use case: A builder method with no matching reader on the class is a compile error naming the method.
    ClassRejectionTest.assertFailsWith("badbuilder_noreader", "no usable reader for builder method [secret]");
  }

  @Test
  public void missingBuildRejected() throws Exception {
    // Use case: A builder with no build() is a compile error naming the builder.
    ClassRejectionTest.assertFailsWith("badbuilder_nobuild", "must declare a public no-argument build()", "NoBuild");
  }

  @Test
  public void nonPublicBuildRejected() throws Exception {
    // Use case: A build() the companion cannot call is a compile error naming the builder.
    ClassRejectionTest.assertFailsWith("badbuilder_buildprivate", "must declare a public no-argument build() returning [demo.BuildPrivate]");
  }

  @Test
  public void nonPublicBuilderClassRejected() throws Exception {
    // Use case: A builder class the companion cannot see is a compile error naming the builder.
    ClassRejectionTest.assertFailsWith("badbuilder_hiddenbuilder", "returns [demo.HiddenBuilder.Builder], which must be public");
  }

  @Test
  public void nonPublicFactoryRejected() throws Exception {
    // Use case: A private builder factory is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_private", "@JSONBuilder on [demo.PrivateFactory]", "must be a public static no-argument method");
  }

  @Test
  public void nonStaticFactoryRejected() throws Exception {
    // Use case: An instance-method builder factory is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_nonstatic", "@JSONBuilder on [demo.NonStaticFactory]", "must be a public static no-argument method");
  }

  @Test
  public void twoFactoriesRejected() throws Exception {
    // Use case: A class with two builder factories is a compile error.
    ClassRejectionTest.assertFailsWith("badbuilder_twofactories", "[demo.TwoFactories]", "more than one @JSONBuilder or @JSONConstructor; exactly one is allowed");
  }
}
