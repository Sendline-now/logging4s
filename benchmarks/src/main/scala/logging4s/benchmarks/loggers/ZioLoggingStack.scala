package logging4s.benchmarks.loggers

import zio.{Cause, Runtime, UIO, Unsafe, ZIO, ZIOAspect}
import zio.logging.{consoleJsonLogger, ConsoleLoggerConfig, LogFilter, LogFormat}

import logging4s.benchmarks.{Order, Sink}

final class ZioLoggingStack(sink: Sink) extends Stack:

  private val order     = Order.sample
  private val failure   = Order.failure
  private val requestId = Order.requestId

  System.setOut(sink.printStream)

  private val config = ConsoleLoggerConfig(LogFormat.default |-| LogFormat.allAnnotations, LogFilter.LogLevelByNameConfig.default)

  private val runtime: Runtime[Any] =
    Unsafe.unsafe { case given Unsafe => Runtime.unsafe.fromLayer(Runtime.removeDefaultLoggers >>> consoleJsonLogger(config)) }

  private def fields: ZIOAspect[Nothing, Any, Nothing, Any, Nothing, Any] =
    ZIOAspect.annotated(
      "order_id"    -> order.id.toString,
      "customer_id" -> order.customerId,
      "total_cents" -> order.totalCents.toString,
      "currency"    -> order.currency,
      "item_count"  -> order.itemCount.toString,
    )

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => ZIO.logDebug("order placed") @@ fields)
  override def infoWithFields(calls: Int): Unit     = run(calls, () => ZIO.logInfo("order placed") @@ fields)
  override def errorWithException(calls: Int): Unit = run(calls, () => ZIO.logErrorCause("payment failed", Cause.fail(failure)) @@ fields)

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => ZIO.logAnnotate("request_id", requestId)(ZIO.logInfo("order placed") @@ fields))

  private def run(calls: Int, call: () => UIO[Unit]): Unit =
    Unsafe.unsafe { case given Unsafe => runtime.unsafe.run(loop(calls, call)).getOrThrow() }

  private def loop(left: Int, call: () => UIO[Unit]): UIO[Unit] =
    if left == 0 then ZIO.unit else call() *> loop(left - 1, call)
