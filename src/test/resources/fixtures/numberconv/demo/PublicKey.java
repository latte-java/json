package demo;

import module org.lattejava.json;

@JSON
@JSONSubtype("public-key")
public record PublicKey(@JSONField(asNumber = true) CoseAlgorithmIdentifier alg) implements Credential {
}
