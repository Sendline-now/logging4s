package logging4s.core

import scala.util.control.NonFatal

private[logging4s] object RenderFailure:

  inline def guarded[A](inline render: A, inline failed: String => A): A =
    try render
    catch case NonFatal(error) => failed(placeholder(error))

  inline def rolledBack(sb: java.lang.StringBuilder)(inline write: Unit, inline failed: String => Unit): Unit =
    val start = sb.length
    try write
    catch
      case NonFatal(error) =>
        sb.setLength(start)
        failed(placeholder(error))

  def placeholder(error: Throwable): String = s"[failed to render: ${error.getClass.getName}]"
