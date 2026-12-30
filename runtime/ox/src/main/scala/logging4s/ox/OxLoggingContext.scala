package logging4s.ox

import scala.annotation.targetName

import ox.{ForkLocal, Ox}

import logging4s.core.{LocalContext, LoggableValue, LoggingContext}

object OxLoggingContext:

  private val local: ForkLocal[LoggingContext] = ForkLocal(LoggingContext.empty)

  def get: LoggingContext = local.get()

  def scoped[A](context: LoggingContext)(f: Ox ?=> A): A = local.supervisedWhere(get + context)(f)

  @targetName("scopedValues")
  def scoped[A](values: LoggableValue*)(f: Ox ?=> A): A = scoped(LoggingContext(values))(f)

trait LocalContextInstance:

  given OxLocalContext: LocalContext[Direct] = new:
    override def use[A](f: LoggingContext => Direct[A]): Direct[A]            = f(OxLoggingContext.get)
    override def scoped[A](context: LoggingContext)(fa: Direct[A]): Direct[A] = OxLoggingContext.scoped(context)(fa)

object LocalContextInstance extends LocalContextInstance
