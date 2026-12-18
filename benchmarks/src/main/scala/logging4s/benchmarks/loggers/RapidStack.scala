package logging4s.benchmarks.loggers

import rapid.Task
import net.logstash.logback.encoder.LogstashEncoder

import logging4s.core.Logging
import logging4s.benchmarks.{Logback, Sink}

import logging4s.rapid.RapidInstances.given
import logging4s.logback.LogbackInstances.given

final class RapidStack(sink: Sink) extends Stack:

  private val name = "bench.logging4s-rapid"

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val log: Logging[Task] = Logging.create[Task](name).sync()
  private val calls              = Logging4sCalls(log)

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => this.calls.debug())
  override def infoWithFields(calls: Int): Unit     = run(calls, () => this.calls.info())
  override def errorWithException(calls: Int): Unit = run(calls, () => this.calls.error())

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => this.calls.placed(log.withContextValues(this.calls.requestScope())))

  private def run(calls: Int, call: () => Task[Unit]): Unit =
    loop(calls, call).sync()

  private def loop(left: Int, call: () => Task[Unit]): Task[Unit] =
    if left == 0 then Task else call().flatMap(_ => loop(left - 1, call))
