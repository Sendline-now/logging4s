package logging4s.benchmarks.loggers

import org.slf4j.{Logger, MDC}
import net.logstash.logback.encoder.LogstashEncoder

import logging4s.benchmarks.{Logback, Order, Sink}

final class Slf4jStack(sink: Sink) extends Stack:

  private val order     = Order.sample
  private val failure   = Order.failure
  private val requestId = Order.requestId

  private val log: Logger = Logback.attach("bench.slf4j", LogstashEncoder(), sink)

  override def debugWhenOff(calls: Int): Unit =
    Stack.repeat(calls) {
      log
        .atDebug()
        .addKeyValue("order_id", Long.box(order.id))
        .addKeyValue("customer_id", order.customerId)
        .addKeyValue("total_cents", Long.box(order.totalCents))
        .addKeyValue("currency", order.currency)
        .addKeyValue("item_count", Int.box(order.itemCount))
        .log("order placed")
    }

  override def infoWithFields(calls: Int): Unit =
    Stack.repeat(calls) {
      log
        .atInfo()
        .addKeyValue("order_id", Long.box(order.id))
        .addKeyValue("customer_id", order.customerId)
        .addKeyValue("total_cents", Long.box(order.totalCents))
        .addKeyValue("currency", order.currency)
        .addKeyValue("item_count", Int.box(order.itemCount))
        .log("order placed")
    }

  override def errorWithException(calls: Int): Unit =
    Stack.repeat(calls) {
      log
        .atError()
        .setCause(failure)
        .addKeyValue("order_id", Long.box(order.id))
        .addKeyValue("customer_id", order.customerId)
        .addKeyValue("total_cents", Long.box(order.totalCents))
        .addKeyValue("currency", order.currency)
        .addKeyValue("item_count", Int.box(order.itemCount))
        .log("payment failed")
    }

  override def infoInRequest(calls: Int): Unit =
    Stack.repeat(calls) {
      MDC.put("request_id", requestId)
      try
        log
          .atInfo()
          .addKeyValue("order_id", Long.box(order.id))
          .addKeyValue("customer_id", order.customerId)
          .addKeyValue("total_cents", Long.box(order.totalCents))
          .addKeyValue("currency", order.currency)
          .addKeyValue("item_count", Int.box(order.itemCount))
          .log("order placed")
      finally MDC.remove("request_id")
    }
