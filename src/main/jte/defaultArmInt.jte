@param org.lattejava.json.jte.CompanionView view
@param String shape
!{
  String arm = "default -> throw new JSONProcessingException(\"Key [\" + keyName(field) + \"] of type [" + view.simpleName() + "] cannot be read from a JSON " + shape + "\");";
}${arm}