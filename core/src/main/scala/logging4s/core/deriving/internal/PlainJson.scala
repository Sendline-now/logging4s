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
      val sb = new java.lang.StringBuilder(json.length + 32)
      value(sb)
      skipSpaces()
      require(index == json.length)
      sb.toString

    private def value(sb: java.lang.StringBuilder): Unit =
      skipSpaces()
      json.charAt(index) match
        case '{' => obj(sb)
        case '[' => array(sb)
        case '"' => string(sb)
        case _   => literal(sb)

    private def obj(sb: java.lang.StringBuilder): Unit =
      style.open(sb): Unit
      members('}') { first =>
        skipSpaces()
        val key = name()
        expect(':')
        style.fieldWith(sb, key, first)(value)
      }
      style.close(sb): Unit

    private def array(sb: java.lang.StringBuilder): Unit =
      sb.append('['): Unit
      members(']') { first =>
        if !first then sb.append(','): Unit
        value(sb)
      }
      sb.append(']'): Unit

    private def members(closing: Char)(member: Boolean => Unit): Unit =
      var first = true
      index += 1
      skipSpaces()

      while json.charAt(index) != closing do
        if !first then expect(',')
        member(first)
        first = false
        skipSpaces()

      index += 1
    end members

    private def name(): String =
      val start = index + 1
      ObjectKeys.unescape(json.substring(start, pastString()))

    private def string(sb: java.lang.StringBuilder): Unit =
      val start = index + 1
      val end   = pastString()
      val slash = json.indexOf('\\', start)

      if slash < 0 || slash >= end
      then sb.append(json, start, end): Unit
      else sb.append(ObjectKeys.unescape(json.substring(start, end))): Unit

    private def pastString(): Int =
      require(json.charAt(index) == '"')
      val end = ObjectKeys.closingQuote(json, index + 1)
      require(end < json.length)
      index = end + 1
      end

    private def literal(sb: java.lang.StringBuilder): Unit =
      val start = index
      while index < json.length && !isDelimiter(json.charAt(index)) do index += 1
      require(index > start)
      sb.append(json, start, index): Unit

    private def expect(char: Char): Unit =
      skipSpaces()
      require(json.charAt(index) == char)
      index += 1

    private def skipSpaces(): Unit =
      while index < json.length && json.charAt(index).isWhitespace do index += 1

    private def isDelimiter(char: Char): Boolean =
      char == ',' || char == '}' || char == ']' || char.isWhitespace
