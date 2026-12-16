package demo;

import module org.lattejava.json;

@JSON
public final class Ticket {
  private final String id;
  private final String issuedBy;
  private final String secret;

  private Ticket(Builder b) {
    this.id = b.id;
    this.issuedBy = b.issuedBy;
    this.secret = b.secret;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return id;
  }

  public String issuedBy() {
    return issuedBy;
  }

  // Not a reader the processor looks for: [secret] is write-only, so it needs none.
  public String revealSecret() {
    return secret;
  }

  public static final class Builder {
    private String id;
    private String issuedBy = "server";
    private String secret;

    private Builder() {
    }

    public Ticket build() {
      return new Ticket(this);
    }

    public Builder id(String id) {
      this.id = id;
      return this;
    }

    @JSONField(readOnly = true)
    public Builder issuedBy(String issuedBy) {
      this.issuedBy = issuedBy;
      return this;
    }

    @JSONField(writeOnly = true)
    public Builder secret(String secret) {
      this.secret = secret;
      return this;
    }
  }
}
