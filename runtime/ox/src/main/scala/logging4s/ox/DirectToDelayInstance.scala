package logging4s.ox

import logging4s.core.Delay

trait DirectToDelayInstance:

  given OxDirectDelay: Delay[Direct] = new:
    override def delay[A](a: => A): Direct[A] = a
    override val unit: Direct[Unit]           = ()

object DirectToDelayInstance extends DirectToDelayInstance
