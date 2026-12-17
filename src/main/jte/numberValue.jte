@param org.lattejava.json.jte.TypeView type
@param String expr
!{
  String number = type.numberAccessor().equals("longValue") ? expr + ".longValue()" : "(long) " + expr + ".intValue()";
}${expr} == null ? null : ${number}