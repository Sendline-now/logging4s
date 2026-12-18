package logging4s.benchmarks.loggers

import logging4s.benchmarks.{Order, Sink}

trait Stack:
  def debugWhenOff(calls: Int): Unit
  def infoWithFields(calls: Int): Unit
  def errorWithException(calls: Int): Unit
  def infoInRequest(calls: Int): Unit

object Stack:

  val names: List[String] =
    List("slf4j", "logging4s", "scribe", "logging4s-cats", "log4cats", "logging4s-zio", "zio-logging", "logging4s-kyo", "logging4s-rapid")

  def apply(name: String, sink: Sink): Stack =
    name match
      case "slf4j"           => Slf4jStack(sink)
      case "logging4s"       => Logging4sStack(sink)
      case "scribe"          => ScribeStack(sink)
      case "logging4s-cats"  => CatsStack(sink)
      case "log4cats"        => Log4catsStack(sink)
      case "logging4s-zio"   => ZioStack(sink)
      case "zio-logging"     => ZioLoggingStack(sink)
      case "logging4s-kyo"   => KyoStack(sink)
      case "logging4s-rapid" => RapidStack(sink)
      case other             => throw IllegalArgumentException(s"no logging stack named $other")

  def checked(name: String): (Stack, Sink) =
    val order = Order.sample
    val sink  = Sink()
    val stack = Stack(name, sink)

    val fields =
      List("order_id", order.id.toString, "customer_id", order.customerId, "total_cents", order.totalCents.toString, "currency", "item_count")

    expect(name, "a debug call below the level", sink.record(stack.debugWhenOff(1)), Nil)
    expect(name, "an info line", sink.record(stack.infoWithFields(1)), "order placed" :: fields)
    expect(name, "an error line", sink.record(stack.errorWithException(1)), "payment failed" :: "card declined by the issuer" :: "Payments" :: fields)
    expect(name, "a line in a request", sink.record(stack.infoInRequest(1)), "order placed" :: "request_id" :: Order.requestId :: fields)

    (stack, sink)
  end checked

  private def expect(name: String, operation: String, lines: List[String], parts: List[String]): Unit =
    if parts.isEmpty && lines.nonEmpty
    then throw IllegalStateException(s"$name wrote ${lines.size} lines for $operation: ${lines.mkString("\n")}")
    else if parts.nonEmpty && lines.size != 1
    then throw IllegalStateException(s"$name wrote ${lines.size} lines for $operation instead of one: ${lines.mkString("\n")}")
    else
      val missing = parts.filterNot(part => lines.exists(_.contains(part)))
      if missing.nonEmpty then throw IllegalStateException(s"$name left ${missing.mkString(", ")} out of $operation: ${lines.mkString}")

  inline def repeat(calls: Int)(inline call: Unit): Unit =
    var left = calls
    while left > 0 do
      call
      left -= 1
