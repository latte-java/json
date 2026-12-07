package demo;

import module java.base;
import module org.lattejava.json;

/** Every member here is expected to draw a distinct @JSONField policy diagnostic. */
@JSON
public record Bad(@JSONField(omitEmpty = true) String notACollection,
                  @JSONField(omitEmpty = true, writeOnly = true) List<String> emptyOnWriteOnly,
                  @JSONField(singleValueAsArray = true) Map<String, String> scalarIntoMap,
                  @JSONField(singleValueAsArray = true, readOnly = true) List<String> scalarOnReadOnly,
                  @JSONField(singleValueAsArray = true) List<Integer> scalarIntoNumbers,
                  @JSONField(ignore = true, omitEmpty = true) List<String> ignoreWithPolicy,
                  @JSONField(ignore = true, singleValueAsArray = true) List<String> ignoreWithScalar) {
}
