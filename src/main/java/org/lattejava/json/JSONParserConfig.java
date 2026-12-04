/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * Parse-time hardening caps: nesting depth, number digit-run length, object/array fan-out, and duplicate-key
 * handling. Construct via {@link #builder()}; {@link #DEFAULT} matches the parser's zero-argument constructor.
 *
 * <p>This type is emitted into a consuming module's exported {@code .json} package rather than its
 * {@code .internal} one, so a consumer can name it in its own public API without re-declaring it. Javadoc here must
 * therefore avoid linking to internal runtime types.
 *
 * @author Brian Pontarelli
 */
public final class JSONParserConfig {
  public static final JSONParserConfig DEFAULT = builder().build();
  private final DuplicateKeyPolicy duplicateKeyPolicy;
  private final int maxArrayElements;
  private final int maxNestingDepth;
  private final int maxNumberLength;
  private final int maxObjectMembers;

  private JSONParserConfig(Builder b) {
    this.maxNestingDepth = b.maxNestingDepth;
    this.maxNumberLength = b.maxNumberLength;
    this.maxObjectMembers = b.maxObjectMembers;
    this.maxArrayElements = b.maxArrayElements;
    this.duplicateKeyPolicy = b.duplicateKeyPolicy;
  }

  public static Builder builder() {
    return new Builder();
  }

  public DuplicateKeyPolicy duplicateKeyPolicy() {
    return duplicateKeyPolicy;
  }

  public int maxArrayElements() {
    return maxArrayElements;
  }

  public int maxNestingDepth() {
    return maxNestingDepth;
  }

  public int maxNumberLength() {
    return maxNumberLength;
  }

  public int maxObjectMembers() {
    return maxObjectMembers;
  }

  /** Mutable, reusable builder. Each {@link #build()} returns a fresh, independent {@link JSONParserConfig}. */
  public static final class Builder {
    private DuplicateKeyPolicy duplicateKeyPolicy = DuplicateKeyPolicy.KEEP_LAST;
    private int maxArrayElements = 10000;
    private int maxNestingDepth = 64;
    private int maxNumberLength = 1000;
    private int maxObjectMembers = 1000;

    private Builder() {
    }

    public JSONParserConfig build() {
      if (maxNestingDepth <= 0) {
        throw new IllegalArgumentException("maxNestingDepth must be > 0 but found [" + maxNestingDepth + "]");
      }
      if (maxNumberLength <= 0) {
        throw new IllegalArgumentException("maxNumberLength must be > 0 but found [" + maxNumberLength + "]");
      }
      if (maxObjectMembers <= 0) {
        throw new IllegalArgumentException("maxObjectMembers must be > 0 but found [" + maxObjectMembers + "]");
      }
      if (maxArrayElements <= 0) {
        throw new IllegalArgumentException("maxArrayElements must be > 0 but found [" + maxArrayElements + "]");
      }
      return new JSONParserConfig(this);
    }

    /**
     * How a repeated member name within one JSON object is resolved. Defaults to
     * {@link DuplicateKeyPolicy#KEEP_LAST}.
     */
    public Builder duplicateKeyPolicy(DuplicateKeyPolicy duplicateKeyPolicy) {
      if (duplicateKeyPolicy == null) {
        throw new IllegalArgumentException("duplicateKeyPolicy must not be null");
      }
      this.duplicateKeyPolicy = duplicateKeyPolicy;
      return this;
    }

    /** Maximum number of elements in a single JSON array. Defaults to 10000. */
    public Builder maxArrayElements(int maxArrayElements) {
      this.maxArrayElements = maxArrayElements;
      return this;
    }

    /**
     * Maximum JSON object/array nesting depth, counted together. The top-level object is level one, so a cap of
     * {@code n} admits exactly {@code n} containers nested inside one another. Defaults to 64.
     */
    public Builder maxNestingDepth(int maxNestingDepth) {
      this.maxNestingDepth = maxNestingDepth;
      return this;
    }

    /**
     * Maximum digit-run length of a single JSON number: integer + fraction + exponent digits. The exponent's value
     * is held to the same number, because it sets how many digits the number expands to: {@code 1e999999999} is
     * ten digits long and a billion digits wide. Defaults to 1000.
     */
    public Builder maxNumberLength(int maxNumberLength) {
      this.maxNumberLength = maxNumberLength;
      return this;
    }

    /** Maximum number of members in a single JSON object. Defaults to 1000. */
    public Builder maxObjectMembers(int maxObjectMembers) {
      this.maxObjectMembers = maxObjectMembers;
      return this;
    }
  }
}
