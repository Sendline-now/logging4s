package logging4s.benchmarks.loggers

import kyo.{AllowUnsafe, Sync}
import net.logstash.logback.encoder.LogstashEncoder

import logging4s.core.Logging
import logging4s.benchmarks.{Logback, Sink}
import logging4s.kyo.{KIO, KyoLoggingContext}

import logging4s.kyo.KyoInstances.given
import logging4s.logback.LogbackInstances.given

final class KyoStack(sink: Sink) extends Stack:

  private given AllowUnsafe = AllowUnsafe.embrace.danger

  private val name = "bench.logging4s-kyo"

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val log: Logging[KIO]        = execute(Logging.create[KIO](name))
  private val contextual: Logging[KIO] = Logging.contextual(log)
  private val calls                    = Logging4sCalls(log)

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => this.calls.debug())
  override def infoWithFields(calls: Int): Unit     = run(calls, () => this.calls.info())
  override def errorWithException(calls: Int): Unit = run(calls, () => this.calls.error())

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => KyoLoggingContext.scoped(this.calls.requestScope())(this.calls.placed(contextual)))

  private def run(calls: Int, call: () => KIO[Unit]): Unit =
    execute(loop(calls, call))

  private def loop(left: Int, call: () => KIO[Unit]): KIO[Unit] =
    if left == 0 then () else call().andThen(loop(left - 1, call))

  private def execute[A](io: KIO[A]): A = Sync.Unsafe.evalOrThrow(io)
