package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record AlreadySupported(@JSONField(asNumber = true) Integer count,
                               @JSONField(asNumber = true) List<Long> counts) {
}
