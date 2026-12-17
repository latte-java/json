package demo;

import module org.lattejava.json;

/** Each member needs only the half of the contract its direction uses. */
@JSON
public record Directional(@JSONField(asNumber = true, readOnly = true) OnlyIntValue out,
                          @JSONField(asNumber = true, writeOnly = true) OnlyFactory in) {
}
