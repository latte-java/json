package demo;

import module org.lattejava.json;

@JSON
@JSONSubtype("changed")
public record Changed(Object value) implements Event {
}
