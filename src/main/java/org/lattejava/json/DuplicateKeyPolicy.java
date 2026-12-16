/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

/**
 * How the parser handles a repeated member name within a single JSON object. RFC 8259 §4 leaves duplicate names
 * implementation-defined, which is exploitable when two systems parse the same bytes and disagree on which occurrence
 * wins.
 *
 * <p>This type is emitted into a consuming module's exported {@code .json} package rather than its
 * {@code .internal} one, so a consumer can name it in its own public API without re-declaring it. Javadoc here must
 * therefore avoid linking to internal runtime types.
 *
 * @author Brian Pontarelli
 */
public enum DuplicateKeyPolicy {
  /** The first occurrence of a repeated key wins; later occurrences are parsed (for well-formedness) and discarded. */
  KEEP_FIRST,
  /** The last occurrence of a repeated key wins, overwriting earlier occurrences. */
  KEEP_LAST,
  /** A repeated key causes the parse to fail. */
  REJECT
}
