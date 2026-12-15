package logging4s.core

import java.util.Locale

import logging4s.core.deriving.internal.JsonReader

private[core] object PrettyYaml:

  private val Indent = 2

  private val Reserved = Set("true", "false", "null", "yes", "no", "on", "off", "y", "n")

  def write(sb: java.lang.StringBuilder, key: String, json: String): Unit =
    sb.append(scalar(JsonString.quoted(key).value)).append(':'): Unit
    RenderFailure.rolledBack(sb)(Writer(sb, json).write(), _ => sb.append(' ').append(LogMessage.sanitize(json)): Unit)

  private final class Writer(sb: java.lang.StringBuilder, json: String) extends JsonReader(json):

    def write(): Unit = whole(node(Indent, nested = false))

    private def node(indent: Int, nested: Boolean): Unit =
      peek() match
        case '{' =>
          val filled = members('}') { first =>
            start(indent, nested && first)
            sb.append(scalar(name())).append(':'): Unit
            node(indent + Indent, nested = false)
          }
          if !filled then sb.append(" {}"): Unit
        case '[' =>
          val filled = members(']') { first =>
            start(indent, nested && first)
            sb.append('-'): Unit
            node(indent + Indent, nested = true)
          }
          if !filled then sb.append(" []"): Unit
        case '"' => sb.append(' ').append(scalar(string())): Unit
        case _   => sb.append(' ').append(LogMessage.sanitize(literal())): Unit

    private def start(indent: Int, sameLine: Boolean): Unit =
      if sameLine then sb.append(' '): Unit else sb.append('\n').append(" " * indent): Unit

  private def scalar(quoted: String): String =
    val text = quoted.substring(1, quoted.length - 1)
    if isPlain(text) then text else LogMessage.sanitize(quoted)

  private def isPlain(text: String): Boolean =
    text.nonEmpty
      && (text.head.isLetter || text.head == '/' || text.head == '_')
      && !text.endsWith(":")
      && !text.endsWith(" ")
      && !text.contains(": ")
      && !text.contains(" #")
      && text.forall(char => char.isLetterOrDigit || " _-./:@?=&+%#,".indexOf(char) >= 0)
      && !Reserved.contains(text.toLowerCase(Locale.ROOT))
