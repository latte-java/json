@param org.lattejava.json.jte.CompanionView view
@param String value
!{
  String statement;
  if (!view.catchAll().isEmpty()) {
    statement = "this." + view.catchAll() + ".put(key, " + value + ");";
  } else if (view.strict()) {
    statement = "throw new JSONProcessingException(\"Unknown JSON key [\" + Conversions.display(key) + \"] for type [" + view.simpleName() + "]\");";
  } else {
    statement = "/* lenient: ignore unknown key */";
  }
}${statement}