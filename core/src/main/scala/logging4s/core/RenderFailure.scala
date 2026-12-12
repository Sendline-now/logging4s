package logging4s.core

import scala.util.control.NonFatal

private[logging4s] object RenderFailure:

  def guarded[A](render: => A, failed: String => A): A =
    try render
    catch case NonFatal(error) => failed(placeholder(error))

  def placeholder(error: Throwable): String = s"[failed to render: ${error.getClass.getName}]"
