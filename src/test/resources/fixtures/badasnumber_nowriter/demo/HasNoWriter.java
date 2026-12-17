package demo;

import module org.lattejava.json;

@JSON
public record HasNoWriter(@JSONField(asNumber = true) NoWriter code) {
}
