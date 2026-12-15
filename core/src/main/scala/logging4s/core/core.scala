package logging4s.core

import scala.annotation.targetName

type Identity[A] = A

type ThrowableEither[A] = Either[Throwable, A]

opaque type ValueKey = String
object ValueKey:
  inline def apply(src: String): ValueKey = src

  val empty: ValueKey = ""

  def combine(keys: ValueKey*): ValueKey =
    if keys.isEmpty then empty
    else
      val head = keys.head
      if keys.forall(_ == head) then head else keys.mkString("_")

  extension (v: ValueKey)
    inline def value: String           = v
    def suffixed(index: Int): ValueKey = s"${v}_$index"

    def pluralized: ValueKey =
      if v.length > 1 && v.endsWith("y") && !"aeiou".contains(v.charAt(v.length - 2)) then s"${v.dropRight(1)}ies"
      else if v.endsWith("s") || v.endsWith("x") || v.endsWith("z") || v.endsWith("ch") || v.endsWith("sh") then s"${v}es"
      else s"${v}s"

opaque type JsonString = String
object JsonString:
  inline def apply(src: String): JsonString = src

  def quoted(raw: String): JsonString =
    if firstEscape(raw) < 0
    then s"\"$raw\""
    else appendQuoted(new java.lang.StringBuilder(raw.length + 16), raw).toString

  val Null: JsonString = "null"

  private def needsEscape(c: Char): Boolean =
    c == '"' || c == '\\' || c < 0x20

  private def firstEscape(raw: String): Int =
    var i = 0
    while i < raw.length && !needsEscape(raw.charAt(i)) do i += 1
    if i < raw.length then i else -1

  private[core] def appendQuoted(sb: java.lang.StringBuilder, raw: String): java.lang.StringBuilder =
    val escape = firstEscape(raw)
    sb.append('"'): Unit

    if escape < 0
    then sb.append(raw): Unit
    else
      sb.append(raw, 0, escape): Unit
      var i = escape
      while i < raw.length do
        appendEscaped(sb, raw.charAt(i))
        i += 1

    sb.append('"')
  end appendQuoted

  private def appendEscaped(sb: java.lang.StringBuilder, c: Char): Unit =
    c match
      case '"'  => sb.append("\\\""): Unit
      case '\\' => sb.append("\\\\"): Unit
      case '\n' => sb.append("\\n"): Unit
      case '\r' => sb.append("\\r"): Unit
      case '\t' => sb.append("\\t"): Unit
      case '\b' => sb.append("\\b"): Unit
      case '\f' => sb.append("\\f"): Unit
      case _    => if c < 0x20 then sb.append("\\u%04x".format(c.toInt)): Unit else sb.append(c): Unit

  def array(elements: JsonString*): JsonString = elements.mkString("[", ",", "]")

  def obj(fields: (String, JsonString)*): JsonString =
    fields.map((key, value) => s"${quoted(key).value}:${value.value}").mkString("{", ",", "}")

  extension (v: JsonString) inline def value: String = v

opaque type PlainString = String
object PlainString:
  inline def apply(src: String): PlainString = src

  def array(elements: PlainString*): PlainString = elements.mkString("[", ",", "]")

  extension (v: PlainString) inline def value: String = v

opaque type LoggingContext = Seq[LoggableValue]
object LoggingContext:
  val empty: LoggingContext = LoggingContext(Seq.empty)

  def apply(values: Seq[LoggableValue]): LoggingContext = LoggableValue.keepLastByKey(values)

  @targetName("applyValue")
  def apply(values: LoggableValue*): LoggingContext = apply(values.toSeq)

  extension (that: LoggingContext)
    inline def values: Seq[LoggableValue] = that

    @targetName("plus")
    infix def +(other: LoggingContext): LoggingContext = LoggableValue.mergeByKey(that, other)
