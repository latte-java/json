package demo;

import module org.lattejava.json;

@JSON
public record AuditEntry(String id, Object newValue, Object oldValue) {
}
