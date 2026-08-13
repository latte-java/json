package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record Claims(@JSONField(omitEmpty = true, singleValueAsArray = true) List<String> aud,
                     @JSONField(omitEmpty = true) Map<String, String> tags,
                     @JSONField(omitEmpty = true) Set<String> scopes,
                     @JSONField(omitEmpty = true) Map<String, Object> dynamic,
                     String iss) {
}
