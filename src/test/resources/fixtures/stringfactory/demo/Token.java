package demo;

import module org.lattejava.json;

@JSON
public record Token(@JSONField(asString = true) Alg alg, String kid) {
}
