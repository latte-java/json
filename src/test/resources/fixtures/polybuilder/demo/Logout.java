package demo;

import module org.lattejava.json;

@JSON
@JSONSubtype("logout")
public record Logout(String user) implements Event {
}
