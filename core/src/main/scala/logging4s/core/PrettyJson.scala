package logging4s.core

import logging4s.core.deriving.internal.ObjectKeys

private[core] object PrettyJson:

  private val Indent = 2

  def write(sb: java.lang.StringBuilder, key: String, json: String): Unit =
    sb.append(LogMessage.sanitize(key)).append(": "): Unit
    write(sb, json)

  private def write(sb: java.lang.StringBuilder, json: String): Unit =
    var depth = 0
    var index = 0

    def line(): Unit =
      sb.append('\n').append(" " * (depth * Indent)): Unit

    while index < json.length do
      json.charAt(index) match
        case '"'                       =>
          val end = math.min(ObjectKeys.closingQuote(json, index + 1) + 1, json.length)
          sb.append(LogMessage.sanitize(json.substring(index, end))): Unit
          index = end - 1
        case char @ ('{' | '[')        =>
          val next = pastSpaces(json, index + 1)
          sb.append(char): Unit

          if next < json.length && isClosing(json.charAt(next))
          then
            sb.append(json.charAt(next)): Unit
            index = next
          else
            depth += 1
            line()
        case char if isClosing(char)   =>
          depth = math.max(depth - 1, 0)
          line()
          sb.append(char): Unit
        case ','                       =>
          sb.append(','): Unit
          line()
        case ':'                       => sb.append(": "): Unit
        case char if char.isWhitespace => ()
        case char                      => sb.append(LogMessage.sanitize(char.toString)): Unit

      index += 1
  end write

  private def isClosing(char: Char): Boolean = char == '}' || char == ']'

  private def pastSpaces(json: String, from: Int): Int =
    var index = from
    while index < json.length && json.charAt(index).isWhitespace do index += 1
    index
