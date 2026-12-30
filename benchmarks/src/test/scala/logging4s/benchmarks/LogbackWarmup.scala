package logging4s.benchmarks

import org.slf4j.LoggerFactory

private[benchmarks] object LogbackWarmup:
  LoggerFactory.getLogger("logging4s-benchmarks-warmup").info("warmup")

  def touch(): Unit = ()
