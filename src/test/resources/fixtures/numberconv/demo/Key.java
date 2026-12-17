package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record Key(String kid,
                  @JSONField(asNumber = true) CoseAlgorithmIdentifier alg,
                  @JSONField(asNumber = true) List<CoseAlgorithmIdentifier> algs,
                  @JSONField(asNumber = true) Map<String, CoseAlgorithmIdentifier> byKid) {
}
