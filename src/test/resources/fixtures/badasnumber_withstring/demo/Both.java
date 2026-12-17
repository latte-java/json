package demo;

import module org.lattejava.json;

@JSON
public record Both(@JSONField(asString = true, asNumber = true) Code code) {
}
