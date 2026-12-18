package logging4s.benchmarks

import java.util.concurrent.TimeUnit

import scala.compiletime.uninitialized

import org.openjdk.jmh.annotations.*

import logging4s.core.Loggable

@State(Scope.Benchmark)
@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.NANOSECONDS)
class CodecBenchmark:

  @Param(
    Array("derived", "jsoniter", "circe", "zio-json", "play-json", "upickle", "borer", "weepickle", "spray-json", "argonaut", "fabric", "json4s")
  )
  var codec: String = uninitialized

  private var loggable: Loggable[Order] = uninitialized
  private var order: Order              = uninitialized

  @Setup
  def setup(): Unit =
    loggable = Codecs(codec)
    order = Order.sample
    CodecBenchmark.expect(codec, "JSON", json(), List("1048576", "\"c-7f3a9e21\"", "\"Keizersgracht 123\"", "\"sku-3003\"", "\"WINTER10\"", "12497"))
    CodecBenchmark.expect(codec, "message text", message(), List("1048576", "c-7f3a9e21", "Keizersgracht 123", "sku-3003", "WINTER10", "12497"))

  @Benchmark
  def json(): String = loggable.json(order).value

  @Benchmark
  def message(): String = loggable.plain(order).value

object CodecBenchmark:

  def expect(codec: String, what: String, rendered: String, parts: List[String]): Unit =
    val missing = parts.filterNot(rendered.contains)
    if missing.nonEmpty then throw IllegalStateException(s"$codec left ${missing.mkString(", ")} out of the $what: $rendered")
