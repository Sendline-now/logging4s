package logging4s.benchmarks.loggers

import scribe.mdc.MDC
import scribe.writer.Writer
import scribe.output.LogOutput
import scribe.output.format.OutputFormat
import scribe.json.ScribeCirceJsonSupport
import scribe.format.{FormatBlock, Formatter}
import scribe.{data, Level, LogRecord, Logger}

import logging4s.benchmarks.{Order, Sink}

final class ScribeStack(sink: Sink) extends Stack:

  private val order     = Order.sample
  private val failure   = Order.failure
  private val requestId = Order.requestId

  private val log: Logger =
    Logger("bench.scribe")
      .orphan()
      .withMinimumLevel(Level.Info)
      .withHandler(formatter = Formatter.fromBlocks(FormatBlock.Messages), writer = ScribeCirceJsonSupport.writer(SinkWriter(sink)))

  override def debugWhenOff(calls: Int): Unit =
    Stack.repeat(calls) {
      log.debug(
        "order placed",
        data("order_id", order.id),
        data("customer_id", order.customerId),
        data("total_cents", order.totalCents),
        data("currency", order.currency),
        data("item_count", order.itemCount),
      )
    }

  override def infoWithFields(calls: Int): Unit =
    Stack.repeat(calls)(placed())

  override def errorWithException(calls: Int): Unit =
    Stack.repeat(calls) {
      log.error(
        "payment failed",
        failure,
        data("order_id", order.id),
        data("customer_id", order.customerId),
        data("total_cents", order.totalCents),
        data("currency", order.currency),
        data("item_count", order.itemCount),
      )
    }

  override def infoInRequest(calls: Int): Unit =
    Stack.repeat(calls) {
      MDC { mdc =>
        mdc.update("request_id", requestId): Unit
        placed()
      }
    }

  private def placed(): Unit =
    log.info(
      "order placed",
      data("order_id", order.id),
      data("customer_id", order.customerId),
      data("total_cents", order.totalCents),
      data("currency", order.currency),
      data("item_count", order.itemCount),
    )

final class SinkWriter(sink: Sink) extends Writer:

  override def write(record: LogRecord, output: LogOutput, outputFormat: OutputFormat): Unit =
    sink.writeLine(output.plainText)
