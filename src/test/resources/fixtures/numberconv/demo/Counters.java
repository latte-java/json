package demo;

import module org.lattejava.json;

@JSON
public record Counters(@JSONField(asNumber = true) Serial serial,
                       @JSONField(asNumber = true) Ticket ticket,
                       @JSONField(asNumber = true) Priority priority) {
}
