/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class SkipObserverTest {
  @Test
  public void skipObserverIsSingleton() {
    // Use case: The skip observer is published as one shared instance.
    assertSame(SkipObserver.INSTANCE, SkipObserver.INSTANCE);
  }

  @Test
  public void skipArrayObserverIsSingleton() {
    // Use case: The skip array observer is published as one shared instance.
    assertSame(SkipArrayObserver.INSTANCE, SkipArrayObserver.INSTANCE);
  }

  @Test
  public void skipObserverScalarCallbacksAreNoOps() {
    // Use case: Every value callback is accepted without effect and the observer finishes with nothing.
    var s = SkipObserver.INSTANCE;
    s.string("a", "v");
    s.integer("b", 1L);
    s.bigInteger("c", BigInteger.TEN);
    s.decimal("d", BigDecimal.ONE);
    s.bool("e", true);
    s.nullValue("f");
    s.object("g", new Object());
    s.array("h", new Object());
    assertNull(s.finish(), "skip observer finish() returns null");
  }

  @Test
  public void skipObserverBeginObjectReturnsSkipObserver() {
    // Use case: A nested object under a skipped key is skipped by the same shared instance.
    assertSame(SkipObserver.INSTANCE.beginObject("x"), SkipObserver.INSTANCE);
  }

  @Test
  public void skipObserverBeginArrayReturnsSkipArrayObserver() {
    // Use case: A nested array under a skipped key is skipped by the shared array instance.
    assertSame(SkipObserver.INSTANCE.beginArray("x"), SkipArrayObserver.INSTANCE);
  }

  @Test
  public void skipArrayObserverScalarCallbacksAreNoOps() {
    // Use case: Every element callback is accepted without effect and the observer finishes with nothing.
    var s = SkipArrayObserver.INSTANCE;
    s.string("v");
    s.integer(1L);
    s.bigInteger(BigInteger.TEN);
    s.decimal(BigDecimal.ONE);
    s.bool(true);
    s.nullValue();
    s.object(new Object());
    s.array(new Object());
    assertNull(s.finish(), "skip array observer finish() returns null");
  }

  @Test
  public void skipArrayObserverBeginObjectReturnsSkipObserver() {
    // Use case: An object element of a skipped array is skipped by the shared object instance.
    assertSame(SkipArrayObserver.INSTANCE.beginObject(), SkipObserver.INSTANCE);
  }

  @Test
  public void skipArrayObserverBeginArrayReturnsSkipArrayObserver() {
    // Use case: An array element of a skipped array is skipped by the same shared instance.
    assertSame(SkipArrayObserver.INSTANCE.beginArray(), SkipArrayObserver.INSTANCE);
  }
}
