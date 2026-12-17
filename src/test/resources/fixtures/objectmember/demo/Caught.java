package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record Caught(Object value, @JSONCatchAll Map<String, Object> extras) {
}
