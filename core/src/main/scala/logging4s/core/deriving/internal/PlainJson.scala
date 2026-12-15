package logging4s.core.deriving.internal

import scala.util.control.NonFatal

import logging4s.core.config.PlainValuesStyle
import logging4s.core.{JsonString, PlainString}

object PlainJson:

  def render(json: JsonString, style: PlainValuesStyle): PlainString =
    try PlainString(Reader(json.value, style).read(json.value.length + 32))
    catch case NonFatal(_) => PlainString(json.value)

  private final class Reader(json: String, style: PlainValuesStyle) extends JsonReader(json):

    def read(capacity: Int): String =
      val sb = new java.lang.StringBuilder(capacity)
      whole(value(sb))
      sb.toString

    private def value(sb: java.lang.StringBuilder): Unit =
      peek() match
        case '{' =>
          style.open(sb): Unit
          members('}')(first => style.fieldWith(sb, nameText(), first)(value)): Unit
          style.close(sb): Unit
        case '[' =>
          sb.append('['): Unit
          members(']') { first =>
            if !first then sb.append(','): Unit
            value(sb)
          }: Unit
          sb.append(']'): Unit
        case '"' => appendText(sb)
        case _   => appendLiteral(sb)
