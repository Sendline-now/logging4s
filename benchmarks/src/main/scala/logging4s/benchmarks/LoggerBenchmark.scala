package logging4s.benchmarks

import java.util.concurrent.TimeUnit

import scala.compiletime.uninitialized

import org.openjdk.jmh.annotations.*

import logging4s.benchmarks.loggers.Stack

@State(Scope.Benchmark)
@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.NANOSECONDS)
class LoggerBenchmark:

  @Param(Array("slf4j", "logging4s", "scribe", "logging4s-cats", "log4cats", "logging4s-zio", "zio-logging", "logging4s-kyo", "logging4s-rapid"))
  var stack: String = uninitialized

  private var logger: Stack = uninitialized
  private var sink: Sink    = uninitialized

  @Setup
  def setup(): Unit =
    val (checked, written) = Stack.checked(stack)
    logger = checked
    sink = written

  @Benchmark
  @OperationsPerInvocation(LoggerBenchmark.Calls)
  def debugWhenOff(): Long =
    logger.debugWhenOff(LoggerBenchmark.Calls)
    sink.written

  @Benchmark
  @OperationsPerInvocation(LoggerBenchmark.Calls)
  def infoWithFields(): Long =
    logger.infoWithFields(LoggerBenchmark.Calls)
    sink.written

  @Benchmark
  @OperationsPerInvocation(LoggerBenchmark.Calls)
  def errorWithException(): Long =
    logger.errorWithException(LoggerBenchmark.Calls)
    sink.written

  @Benchmark
  @OperationsPerInvocation(LoggerBenchmark.Calls)
  def infoInRequest(): Long =
    logger.infoInRequest(LoggerBenchmark.Calls)
    sink.written

object LoggerBenchmark:
  final val Calls = 1000
