package demo;

import module org.lattejava.json;

@JSON
public record HasNoReader(@JSONField(asNumber = true) NoReader code) {
}
