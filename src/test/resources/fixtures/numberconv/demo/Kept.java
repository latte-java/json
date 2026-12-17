package demo;

import module java.base;
import module org.lattejava.json;

@JSON(omitNulls = false)
public record Kept(@JSONField(asNumber = true) CoseAlgorithmIdentifier alg,
                   @JSONField(asNumber = true) List<CoseAlgorithmIdentifier> algs) {
}
