package logging4s.core.deriving.internal

private[core] abstract class JsonReader(json: String):
  private var index = 0

  protected final def whole(value: => Unit): Unit =
    value
    skipSpaces()
    require(index == json.length)

  protected final def peek(): Char =
    skipSpaces()
    json.charAt(index)

  protected final def members(closing: Char)(member: Boolean => Unit): Boolean =
    var first = true
    index += 1

    while peek() != closing do
      if !first then expect(',')
      member(first)
      first = false

    index += 1
    !first
  end members

  protected final def name(): String =
    val quoted = string()
    expect(':')
    quoted

  protected final def string(): String =
    val start = openString()
    json.substring(start, pastString())

  protected final def literal(): String =
    val start = openLiteral()
    json.substring(start, pastLiteral())

  protected final def nameText(): String =
    val start = openString() + 1
    val text  = ObjectKeys.unescape(json.substring(start, pastString() - 1))
    expect(':')
    text

  protected final def appendText(sb: java.lang.StringBuilder): Unit =
    val start = openString() + 1
    val end   = pastString() - 1
    val slash = json.indexOf('\\', start)

    if slash < 0 || slash >= end
    then sb.append(json, start, end): Unit
    else sb.append(ObjectKeys.unescape(json.substring(start, end))): Unit

  protected final def appendLiteral(sb: java.lang.StringBuilder): Unit =
    val start = openLiteral()
    sb.append(json, start, pastLiteral()): Unit

  private def openString(): Int =
    require(peek() == '"')
    index

  private def pastString(): Int =
    val end = ObjectKeys.closingQuote(json, index + 1)
    require(end < json.length)
    index = end + 1
    index

  private def openLiteral(): Int =
    skipSpaces()
    index

  private def pastLiteral(): Int =
    val start = index
    while index < json.length && !isDelimiter(json.charAt(index)) do index += 1
    require(index > start)
    index

  private def expect(char: Char): Unit =
    require(peek() == char)
    index += 1

  private def skipSpaces(): Unit =
    while index < json.length && json.charAt(index).isWhitespace do index += 1

  private def isDelimiter(char: Char): Boolean =
    char == ',' || char == '}' || char == ']' || char.isWhitespace
