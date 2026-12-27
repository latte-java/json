@import org.lattejava.json.jte.CompanionView
@import org.lattejava.json.jte.Component
@param CompanionView view
!{var comps = view.typedComponents();}
!{int discField = comps.size();}
!{boolean hasSpan = comps.stream().anyMatch(Component::isStringSpan);}
!{boolean hasDouble = comps.stream().anyMatch(c -> c.deserialize() && c.type().isNumeric() && (c.type().name().equals("double") || c.type().name().equals("java.lang.Double")));}
  @Override public int field(byte[] src, int offset, int length) {
    ${view.fieldMatcher()}
    return -1;
  }
  @Override public int fieldOf(String key) {
    return switch (key) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize())
      case "${comps.get(i).wireKey()}" -> ${i};
@endif
@endfor
@if(!view.discriminatorKey().isEmpty())
      case "${view.discriminatorKey()}" -> ${discField};
@endif
      default -> -1;
    };
  }
  @Override public boolean dispatchUnknown() {
    return ${!view.catchAll().isEmpty() || view.strict()};
  }
@if(!view.catchAll().isEmpty())
  @Override public boolean hasUnknownKey(String key) {
    return this.${view.catchAll()}.containsKey(key);
  }
  @Override public boolean tracksUnknownKeys() {
    return true;
  }
@endif
  private static String keyName(int field) {
    return switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize())
      case ${i} -> "${comps.get(i).wireKey()}";
@endif
@endfor
@if(!view.discriminatorKey().isEmpty())
      case ${discField} -> "${view.discriminatorKey()}";
@endif
      default -> "?";
    };
  }
  @Override public void string(int field, String value) {
    switch (field) {
@if(!view.discriminatorKey().isEmpty())
      case ${discField} -> { /* discriminator: ignore */ }
@endif
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).isFormatted())
      case ${i} -> this.${comps.get(i).name()} = Conversions.toFormatted(${comps.get(i).formatterField()}, value, ${comps.get(i).formatType()}::from, "${comps.get(i).formatType()}");
@elseif(comps.get(i).deserialize() && (comps.get(i).type().isStringForm() || comps.get(i).type().isStringConvertible()) && !comps.get(i).isEpochInstant())
      case ${i} -> this.${comps.get(i).name()} = @template.fromString(type = comps.get(i).type(), expr = "value");
@elseif(comps.get(i).deserialize() && comps.get(i).type().isObject())
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "string")
    }
  }
@if(hasSpan)
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).isStringSpan() && comps.get(i).type().isEnum())
  private static final ${comps.get(i).type().name()}[] ENUM_CONSTANTS_${comps.get(i).name()} = ${comps.get(i).type().name()}.values();
  private static final byte[][] ENUM_NAMES_${comps.get(i).name()} = Conversions.enumNames(ENUM_CONSTANTS_${comps.get(i).name()});
@endif
@endfor
  @Override public void stringSpan(int field, byte[] src, int start, int end) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).isStringSpan() && comps.get(i).type().isEnum())
      case ${i} -> this.${comps.get(i).name()} = Conversions.toEnum(${comps.get(i).type().name()}.class, ENUM_CONSTANTS_${comps.get(i).name()}, ENUM_NAMES_${comps.get(i).name()}, src, start, end);
@elseif(comps.get(i).isStringSpan())
      case ${i} -> this.${comps.get(i).name()} = Conversions.to${comps.get(i).type().simpleName()}(src, start, end);
@endif
@endfor
      default -> throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
    }
  }
@endif
  @Override public void integer(int field, long value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).isEpochInstant())
      case ${i} -> this.${comps.get(i).name()} = ${comps.get(i).epochFactory()}(value);
@elseif(comps.get(i).deserialize() && comps.get(i).type().isNumeric())
      case ${i} -> this.${comps.get(i).name()} = @template.narrow(type = comps.get(i).type(), source = "integer");
@elseif(comps.get(i).deserialize() && comps.get(i).type().isObject())
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "number")
    }
  }
  @Override public void bigInteger(int field, BigInteger value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).type().isNumeric())
      case ${i} -> this.${comps.get(i).name()} = @template.narrow(type = comps.get(i).type(), source = "bigInteger");
@elseif(comps.get(i).deserialize() && comps.get(i).type().isObject())
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "number")
    }
  }
  @Override public void decimal(int field, BigDecimal value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).type().isNumeric())
      case ${i} -> this.${comps.get(i).name()} = @template.narrow(type = comps.get(i).type(), source = "decimal");
@elseif(comps.get(i).deserialize() && comps.get(i).type().isObject())
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "number")
    }
  }
@if(hasDouble)
  @Override public boolean decimalAsDouble(int field) {
    return switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).type().isNumeric() && (comps.get(i).type().name().equals("double") || comps.get(i).type().name().equals("java.lang.Double")))
      case ${i} -> true;
@endif
@endfor
      default -> false;
    };
  }
  @Override public void floating(int field, double value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).type().isNumeric() && (comps.get(i).type().name().equals("double") || comps.get(i).type().name().equals("java.lang.Double")))
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "number")
    }
  }
@endif
  @Override public void bool(int field, boolean value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && (comps.get(i).type().isBool() || comps.get(i).type().isObject()))
      case ${i} -> this.${comps.get(i).name()} = value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "boolean")
    }
  }
  @Override public void nullValue(int field) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && comps.get(i).type().isPrimitive())
      case ${i} -> throw new JSONProcessingException("null for primitive field [${comps.get(i).name()}]");
@elseif(comps.get(i).deserialize())
      case ${i} -> this.${comps.get(i).name()} = null;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "null")
    }
  }
  @Override public JSONObjectHandler beginObject(int field) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && (comps.get(i).type().isDynamicMap() || comps.get(i).type().isObject()))
      case ${i} -> { return new AnyObjectObserver(); }
@elseif(comps.get(i).deserialize() && comps.get(i).type().isMap())
      case ${i} -> { return new JSONPlanMapObserver<>(${comps.get(i).name()}$plan); }
@elseif(comps.get(i).deserialize() && comps.get(i).type().hasCompanion())
      case ${i} -> { return new ${comps.get(i).type().nestedCompanion()}(); }
@endif
@endfor
    }
    throw new JSONProcessingException("Key [" + keyName(field) + "] of type [${view.simpleName()}] cannot be read from a JSON object");
  }
  @SuppressWarnings("unchecked")
  @Override public void object(int field, Object value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && (comps.get(i).type().isMap() || comps.get(i).type().hasCompanion() || comps.get(i).type().isObject()))
      case ${i} -> this.${comps.get(i).name()} = (@template.declType(type = comps.get(i).type())) value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "object")
    }
  }
  @Override public JSONArrayObserver<?> beginArray(int field) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && (comps.get(i).type().isList() || comps.get(i).type().isSet()))
      case ${i} -> { return JSONPlanArrayObserver.of(${comps.get(i).name()}$plan); }
@elseif(comps.get(i).deserialize() && comps.get(i).type().isObject())
      case ${i} -> { return new AnyArrayObserver(); }
@endif
@endfor
    }
    throw new JSONProcessingException("Key [" + keyName(field) + "] of type [${view.simpleName()}] cannot be read from a JSON array");
  }
  @SuppressWarnings("unchecked")
  @Override public void array(int field, Object value) {
    switch (field) {
@for(int i = 0; i < comps.size(); i++)
@if(comps.get(i).deserialize() && (comps.get(i).type().isList() || comps.get(i).type().isSet() || comps.get(i).type().isObject()))
      case ${i} -> this.${comps.get(i).name()} = (@template.declType(type = comps.get(i).type())) value;
@endif
@endfor
      @template.defaultArmInt(view = view, shape = "array")
    }
  }
  <%-- The parser calls the String-keyed callbacks only for a key field() and fieldOf() did not claim, so each one
       handles an unknown key and nothing else. Declared members are read by the int-keyed callbacks above. --%>
  @Override public void string(String key, String value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public void integer(String key, long value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public void bigInteger(String key, BigInteger value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public void decimal(String key, BigDecimal value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public void bool(String key, boolean value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public void nullValue(String key) {
    @template.unknownKey(view = view, value = "null")
  }
  @Override public JSONObjectHandler beginObject(String key) {
@if(!view.catchAll().isEmpty())
    return new AnyObjectObserver();
@elseif(view.strict())
    throw new JSONProcessingException("Unknown JSON key [" + Conversions.display(key) + "] for type [${view.simpleName()}]");
@else
    return SkipObserver.INSTANCE;
@endif
  }
  @Override public void object(String key, Object value) {
    @template.unknownKey(view = view, value = "value")
  }
  @Override public JSONArrayObserver<?> beginArray(String key) {
@if(!view.catchAll().isEmpty())
    return new AnyArrayObserver();
@elseif(view.strict())
    throw new JSONProcessingException("Unknown JSON key [" + Conversions.display(key) + "] for type [${view.simpleName()}]");
@else
    return SkipArrayObserver.INSTANCE;
@endif
  }
  @Override public void array(String key, Object value) {
    @template.unknownKey(view = view, value = "value")
  }
@if(!view.raw().isEmpty())
  @Override public void raw(byte[] src, int start, int end) {
    this.${view.raw()} = Conversions.rawString(src, start, end);
  }
@endif
  @Override public boolean reset() {
@for(Component c : view.components())
@if(c.isCatchAll())
    this.${c.name()} = new java.util.LinkedHashMap<>();
@elseif(!c.type().isPrimitive())
    this.${c.name()} = null;
@elseif(c.type().name().equals("boolean"))
    this.${c.name()} = false;
@else
    this.${c.name()} = 0;
@endif
@endfor
    return true;
  }
  @Override public ${view.simpleName()} finish() {
@if(view.beanConstructed())
    ${view.simpleName()} value = new ${view.simpleName()}();
@for(Component c : view.components())
@if(c.deserialize())
@if(c.writeIsSetter())
    value.${c.write()}(this.${c.name()});
@else
    value.${c.write()} = this.${c.name()};
@endif
@endif
@endfor
    return value;
@elseif(!view.builderFactory().isEmpty())
    var builder = ${view.simpleName()}.${view.builderFactory()}();
@for(Component c : view.components())
@if(c.deserialize())
    builder.${c.write()}(this.${c.name()});
@endif
@endfor
    return builder.build();
@else
    return new ${view.simpleName()}(@for(int i = 0; i < view.components().size(); i++)${i > 0 ? ", " : ""}this.${view.components().get(i).name()}@endfor);
@endif
  }