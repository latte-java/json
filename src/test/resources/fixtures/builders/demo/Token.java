package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public final class Token {
  private final Map<String, Object> claims;
  private final int count;
  private final String id;
  private final String kind;
  private final List<String> tags;

  private Token(Builder b) {
    this.claims = Collections.unmodifiableMap(new LinkedHashMap<>(b.claims));
    this.count = b.count;
    this.id = b.id;
    this.kind = b.kind;
    this.tags = b.tags;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public Map<String, Object> claims() {
    return claims;
  }

  public int count() {
    return count;
  }

  public String id() {
    return id;
  }

  public String kind() {
    return kind;
  }

  public List<String> tags() {
    return tags;
  }

  public static final class Builder {
    private final Map<String, Object> claims = new LinkedHashMap<>();
    private int count;
    private String id;
    private String kind = "default";
    private List<String> tags;

    private Builder() {
    }

    public Token build() {
      return new Token(this);
    }

    public Builder claim(String name, Object value) {
      if (name.startsWith("x-")) {
        throw new IllegalArgumentException("Claim [" + name + "] is reserved");
      }
      claims.put(name, value);
      return this;
    }

    @JSONCatchAll
    public Builder claims(Map<String, Object> claims) {
      claims.forEach(this::claim);
      return this;
    }

    public Builder count(int count) {
      this.count = count;
      return this;
    }

    @JSONField(ignore = true)
    public Builder count(String count) {
      return count(Integer.parseInt(count));
    }

    // An ignored method is not a member, so neither its unsupported parameter type nor its lack of a reader matters.
    @JSONField(ignore = true)
    public Builder from(Token other) {
      this.id = other.id;
      return this;
    }

    public Builder id(String id) {
      this.id = id;
      return this;
    }

    public Builder kind(String kind) {
      this.kind = kind;
      return this;
    }

    @JSONField(name = "tag_list")
    public Builder tags(List<String> tags) {
      this.tags = tags;
      return this;
    }
  }
}
