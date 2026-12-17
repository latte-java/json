package demo;

import module org.lattejava.json;

@JSON(omitNulls = false)
public record Kept(Object value) {
}
