package logging4s.core.deriving.internal

private[internal] object ObjectKeys:

  def isObject(json: String): Boolean =
    json.length >= 2 && json.charAt(0) == '{' && json.charAt(json.length - 1) == '}'

  def of(json: String): List[String] =
    val keys  = List.newBuilder[String]
    var index = 0
    var depth = 0
    var isKey = false

    while index < json.length do
      json.charAt(index) match
        case '"'               =>
          val end = closingQuote(json, index + 1)
          if isKey && depth == 1 then keys += unescape(json.substring(index + 1, end))
          isKey = false
          index = end
        case '{' | '['         =>
          depth += 1
          isKey = depth == 1
        case '}' | ']'         => depth -= 1
        case ',' if depth == 1 => isKey = true
        case _                 => ()

      index += 1

    keys.result()
  end of

  private def closingQuote(json: String, from: Int): Int =
    var index = from
    while index < json.length && json.charAt(index) != '"' do index += (if json.charAt(index) == '\\' then 2 else 1)
    math.min(index, json.length)

  private def unescape(key: String): String =
    if key.indexOf('\\') < 0
    then key
    else
      val sb    = new java.lang.StringBuilder(key.length)
      var index = 0

      while index < key.length do
        val char = key.charAt(index)

        if char != '\\' || index + 1 >= key.length
        then
          sb.append(char): Unit
          index += 1
        else if key.charAt(index + 1) == 'u' && index + 6 <= key.length
        then
          sb.append(Integer.parseInt(key.substring(index + 2, index + 6), 16).toChar): Unit
          index += 6
        else
          sb.append(unescaped(key.charAt(index + 1))): Unit
          index += 2

      sb.toString
  end unescape

  private def unescaped(char: Char): Char =
    char match
      case 'n'   => '\n'
      case 'r'   => '\r'
      case 't'   => '\t'
      case 'b'   => '\b'
      case 'f'   => '\f'
      case other => other
