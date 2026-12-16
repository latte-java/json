package demo;

import module org.lattejava.json;

@JSON
public record Audit(String id, Event event) {
}
