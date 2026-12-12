package logging4s.core.deriving.internal

import scala.util.control.NonFatal

import logging4s.core.config.PlainValuesStyle
import logging4s.core.{JsonString, PlainString}

object PlainJson:

  def render(json: JsonString, style: PlainValuesStyle): PlainString =
    try PlainString(Reader(json.value, style).read())
    catch case NonFatal(_) => PlainString(json.value)

  private final class Reader(json: String, style: PlainValuesStyle):
    private var index = 0

    def read(): String =
      val text = value()
      skipSpaces()
      require(index == json.length)
      text

    private def value(): String =
      skipSpaces()
      json.charAt(index) match
        case '{' => style.renderFields(members('}')(field()))
        case '[' => members(']')(value()).mkString("[", ",", "]")
        case '"' => string()
        case _   => literal()

    private def field(): (String, String) =
      skipSpaces()
      val key = string()
      expect(':')
      key -> value()

    private def members[A](closing: Char)(member: => A): Seq[A] =
      index += 1
      skipSpaces()

      if json.charAt(index) == closing
      then
        index += 1
        Nil
      else
        val found = Seq.newBuilder[A]
        found += member
        skipSpaces()

        while json.charAt(index) != closing do
          expect(',')
          found += member
          skipSpaces()

        index += 1
        found.result()
    end members

    private def string(): String =
      require(json.charAt(index) == '"')
      val end  = ObjectKeys.closingQuote(json, index + 1)
      val text = ObjectKeys.unescape(json.substring(index + 1, end))
      index = end + 1
      text

    private def literal(): String =
      val start = index
      while index < json.length && !isDelimiter(json.charAt(index)) do index += 1
      require(index > start)
      json.substring(start, index)

    private def expect(char: Char): Unit =
      skipSpaces()
      require(json.charAt(index) == char)
      index += 1

    private def skipSpaces(): Unit =
      while index < json.length && json.charAt(index).isWhitespace do index += 1

    private def isDelimiter(char: Char): Boolean =
      char == ',' || char == '}' || char == ']' || char.isWhitespace
