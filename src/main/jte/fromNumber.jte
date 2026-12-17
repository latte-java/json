@param org.lattejava.json.jte.TypeView type
@param String expr
!{
  boolean factory = type.numberFactoryParameter() != null;
  String parameter = factory ? type.numberFactoryParameter() : type.numberConstructorParameter();
  String argument = parameter.equals("long") ? "n" : "Math.toIntExact(n)";
  String call = (factory ? type.name() + ".of(" : "new " + type.name() + "(") + argument + ")";
}Conversions.fromNumber(n -> ${call}, "${type.simpleName()}", ${expr})