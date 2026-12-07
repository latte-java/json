package demo;

import module org.lattejava.json;

@JSON
@JSONSubtype("login")
public final class Login implements Event {
  private final int attempts;
  private final String user;

  private Login(Builder b) {
    this.attempts = b.attempts;
    this.user = b.user;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public int attempts() {
    return attempts;
  }

  public String user() {
    return user;
  }

  public static final class Builder {
    private int attempts;
    private String user;

    private Builder() {
    }

    public Builder attempts(int attempts) {
      this.attempts = attempts;
      return this;
    }

    public Login build() {
      return new Login(this);
    }

    public Builder user(String user) {
      this.user = user;
      return this;
    }
  }
}
