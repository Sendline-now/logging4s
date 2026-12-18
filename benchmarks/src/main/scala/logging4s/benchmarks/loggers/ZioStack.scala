package logging4s.benchmarks.loggers

import zio.{Runtime, Task, Unsafe, ZIO}
import net.logstash.logback.encoder.LogstashEncoder

import logging4s.core.Logging
import logging4s.zio.ZioLoggingContext
import logging4s.benchmarks.{Logback, Sink}

import logging4s.zio.ZioInstances.given
import logging4s.logback.LogbackInstances.given

final class ZioStack(sink: Sink) extends Stack:

  private val name    = "bench.logging4s-zio"
  private val runtime = Runtime.default

  Logback.attach(name, LogstashEncoder(), sink): Unit

  private val log: Logging[Task]        = execute(Logging.create[Task](name))
  private val contextual: Logging[Task] = Logging.contextual(log)
  private val calls                     = Logging4sCalls(log)

  override def debugWhenOff(calls: Int): Unit       = run(calls, () => this.calls.debug())
  override def infoWithFields(calls: Int): Unit     = run(calls, () => this.calls.info())
  override def errorWithException(calls: Int): Unit = run(calls, () => this.calls.error())

  override def infoInRequest(calls: Int): Unit =
    run(calls, () => ZioLoggingContext.scoped(this.calls.requestScope())(this.calls.placed(contextual)))

  private def run(calls: Int, call: () => Task[Unit]): Unit =
    execute(loop(calls, call))

  private def loop(left: Int, call: () => Task[Unit]): Task[Unit] =
    if left == 0 then ZIO.unit else call() *> loop(left - 1, call)

  private def execute[A](task: Task[A]): A =
    Unsafe.unsafe { case given Unsafe => runtime.unsafe.run(task).getOrThrow() }
