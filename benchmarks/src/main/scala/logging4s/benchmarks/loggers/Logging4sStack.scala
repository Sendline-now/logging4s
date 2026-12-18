package logging4s.benchmarks.loggers

import net.logstash.logback.encoder.LogstashEncoder

import logging4s.core.{Identity, Logging}
import logging4s.benchmarks.{Logback, Sink}

import logging4s.logback.LogbackInstances.given

final class Logging4sStack(sink: Sink) extends Stack:

  private val name = "bench.logging4s"

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val log: Logging[Identity] = Logging.createUnsafe(name)
  private val calls                  = Logging4sCalls(log)

  override def debugWhenOff(calls: Int): Unit       = Stack.repeat(calls)(this.calls.debug())
  override def infoWithFields(calls: Int): Unit     = Stack.repeat(calls)(this.calls.info())
  override def errorWithException(calls: Int): Unit = Stack.repeat(calls)(this.calls.error())

  override def infoInRequest(calls: Int): Unit =
    Stack.repeat(calls)(this.calls.placed(log.withContextValues(this.calls.requestScope())))
