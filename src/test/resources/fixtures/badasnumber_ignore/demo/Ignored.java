package demo;

import module org.lattejava.json;

@JSON
public record Ignored(String id, @JSONField(ignore = true, asNumber = true) Integer count) {
}
