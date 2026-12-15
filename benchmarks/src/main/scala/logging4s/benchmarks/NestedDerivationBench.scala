package logging4s.benchmarks

import java.util.concurrent.TimeUnit

import org.openjdk.jmh.annotations.*

import com.github.plokhotnyuk.jsoniter_scala.core.JsonValueCodec
import com.github.plokhotnyuk.jsoniter_scala.macros.JsonCodecMaker

import logging4s.core.Loggable
import logging4s.json.jsoniter.JsoniterInstances.given

object NestedDerivationBench:

  final case class Customer(id: Int, name: String, age: Int, active: Boolean, score: Double, plan: String) derives Loggable
  final case class Line(sku: String, quantity: Int, price: Double) derives Loggable

  final case class Order(
      id: Long,
      customer: Customer,
      lines: List[Line],
      labels: Map[String, String],
      note: Option[String],
      city: String,
  ) derives Loggable

  given JsonValueCodec[Order] = JsonCodecMaker.make

  val customer: Customer = Customer(42, "John Doe", 33, true, 9.75, "premium")

  val order: Order = Order(
    id = 1234567890L,
    customer = customer,
    lines = List.tabulate(10)(index => Line(s"sku-$index", index, index * 1.25)),
    labels = Map("channel" -> "web", "campaign" -> "spring"),
    note = Some("leave at \"door\""),
    city = "Amsterdam",
  )

  val derivedOrder: Loggable[Order]      = Loggable[Order]
  val fromEncodersOrder: Loggable[Order] = Loggable.fromEncoders

@State(Scope.Benchmark)
@BenchmarkMode(Array(Mode.Throughput))
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 4, time = 2)
@Measurement(iterations = 5, time = 2)
@Fork(2)
class NestedDerivationBench:

  import NestedDerivationBench.*

  @Benchmark
  def derivedJson: String = derivedOrder.json(order).value

  @Benchmark
  def derivedPlain: String = derivedOrder.plain(order).value

  @Benchmark
  def fromEncodersJson: String = fromEncodersOrder.json(order).value

  @Benchmark
  def fromEncodersPlain: String = fromEncodersOrder.plain(order).value
