package logging4s.benchmarks.loggers

import cats.effect.IO
import cats.effect.unsafe.IORuntime
import org.typelevel.log4cats.slf4j.Slf4jLogger
import net.logstash.logback.encoder.LogstashEncoder
import org.typelevel.log4cats.{SelfAwareStructuredLogger, StructuredLogger}

import logging4s.benchmarks.{Logback, Order, Sink}

final class Log4catsStack(sink: Sink) extends Stack:

  private val name    = "bench.log4cats"
  private val runtime = IORuntime.global

  private val order     = Order.sample
  private val failure   = Order.failure
  private val requestId = Order.requestId

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val log: SelfAwareStructuredLogger[IO] = Slf4jLogger.getLoggerFromName[IO](name)

  private def fields: Map[String, String] =
    Map(
      "order_id"    -> order.id.toString,
      "customer_id" -> order.customerId,
      "total_cents" -> order.totalCents.toString,
      "currency"    -> order.currency,
      "item_count"  -> order.itemCount.toString,
    )

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => log.debug(fields)("order placed"))
  override def infoWithFields(calls: Int): Unit     = run(calls, () => log.info(fields)("order placed"))
  override def errorWithException(calls: Int): Unit = run(calls, () => log.error(fields, failure)("payment failed"))

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => StructuredLogger.withContext(log)(Map("request_id" -> requestId)).info(fields)("order placed"))

  private def run(calls: Int, call: () => IO[Unit]): Unit =
    loop(calls, call).unsafeRunSync()(using runtime)

  private def loop(left: Int, call: () => IO[Unit]): IO[Unit] =
    if left == 0 then IO.unit else call() >> loop(left - 1, call)
