package logging4s.benchmarks.loggers

import cats.effect.IO
import cats.effect.unsafe.IORuntime
import net.logstash.logback.encoder.LogstashEncoder

import logging4s.cats.IOLocalContext
import logging4s.benchmarks.{Logback, Sink}
import logging4s.core.{LocalContext, Logging}

import logging4s.cats.CatsInstances.given
import logging4s.logback.LogbackInstances.given

final class CatsStack(sink: Sink) extends Stack:

  private val name    = "bench.logging4s-cats"
  private val runtime = IORuntime.global

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val local: LocalContext[IO] = IOLocalContext.make.unsafeRunSync()(using runtime)
  private val log: Logging[IO]        = Logging.create[IO](name).unsafeRunSync()(using runtime)
  private val contextual: Logging[IO] = Logging.contextual(log)(using local)
  private val calls                   = Logging4sCalls(log)

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => this.calls.debug())
  override def infoWithFields(calls: Int): Unit     = run(calls, () => this.calls.info())
  override def errorWithException(calls: Int): Unit = run(calls, () => this.calls.error())

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => local.scoped(this.calls.requestScope())(this.calls.placed(contextual)))

  private def run(calls: Int, call: () => IO[Unit]): Unit =
    loop(calls, call).unsafeRunSync()(using runtime)

  private def loop(left: Int, call: () => IO[Unit]): IO[Unit] =
    if left == 0 then IO.unit else call() >> loop(left - 1, call)
