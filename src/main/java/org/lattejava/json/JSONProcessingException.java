/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

/**
 * Runtime exception thrown by the JSON parser, builder, and generated companion classes on any parse or
 * serialization failure, and the only exception type this library raises. Messages wrap runtime values in
 * {@code [brackets]} and include the JSON-path of the failure when known.
 *
 * <p>Copied into the consumer's unexported {@code <module>.internal}, which hides it from other modules but not
 * from the consuming one, so an application can catch it directly. A library's callers cannot name it, yet it is
 * unchecked and reaches them regardless: catch it at public entry points and rethrow as your own type.
 *
 * @author Brian Pontarelli
 */
public class JSONProcessingException extends RuntimeException {
  public JSONProcessingException(String message) {
    super(message);
  }

  public JSONProcessingException(String message, Throwable cause) {
    super(message, cause);
  }
}
