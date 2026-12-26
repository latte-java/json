package demo;

import module org.lattejava.json;

@JSON
public record Keys(int a, int ab, int abcdefgh, int abcdefghi, int abcdefghj, int abcdefghijklmnop,
                   int abcdefghijklmnopq, int abcdefghijklmnopr, @JSONField(name = "Ünï_Key9") int unicode,
                   @JSONField(name = "UPPER_42") int upper) {
}
