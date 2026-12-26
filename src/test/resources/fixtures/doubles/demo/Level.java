package demo;

import module org.lattejava.json;

@JSON
@JSONSubtype("level")
public record Level(double value) implements Gauge {
}
