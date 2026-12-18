package logging4s.benchmarks

import java.util.concurrent.TimeUnit

import scala.compiletime.uninitialized

import org.openjdk.jmh.annotations.*

import logging4s.core.syntax.all.*
import logging4s.core.{Identity, Logging}

@State(Scope.Benchmark)
@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.NANOSECONDS)
class BackendBenchmark:

  @Param(Array("logback-logstash", "logback-logging4s", "log4j2", "console", "slf4j", "logback-fields-only"))
  var backend: String = uninitialized

  private var log: Logging[Identity] = uninitialized
  private var sink: Sink             = uninitialized
  private var order: Order           = uninitialized

  @Setup
  def setup(): Unit =
    sink = Sink()
    log = Backends(backend, sink)
    order = Order.sample
    BackendBenchmark.expect(
      backend,
      "five fields",
      sink.record(fields(): Unit),
      List("order placed", "order_id", "1048576", "customer_id", "item_count")
    )
    BackendBenchmark.expect(
      backend,
      "an order",
      sink.record(wholeOrder(): Unit),
      List("order placed", "c-7f3a9e21", "Keizersgracht 123", "sku-3003", "WINTER10")
    )

  @Benchmark
  def fields(): Long =
    log.info(
      "order placed",
      order.id.asLogValue("order_id"),
      order.customerId.asLogValue("customer_id"),
      order.totalCents.asLogValue("total_cents"),
      order.currency.asLogValue("currency"),
      order.itemCount.asLogValue("item_count"),
    )
    sink.written

  @Benchmark
  def wholeOrder(): Long =
    log.info("order placed", order)
    sink.written

object BackendBenchmark:

  def expect(backend: String, what: String, lines: List[String], parts: List[String]): Unit =
    val missing = parts.filterNot(part => lines.exists(_.contains(part)))
    if lines.size != 1 || missing.nonEmpty then
      throw IllegalStateException(s"$backend wrote ${lines.size} lines for $what, without ${missing.mkString(", ")}: ${lines.mkString("\n")}")
