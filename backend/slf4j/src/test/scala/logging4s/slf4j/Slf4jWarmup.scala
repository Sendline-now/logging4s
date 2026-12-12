package logging4s.slf4j

import org.slf4j.LoggerFactory

private[slf4j] object Slf4jWarmup:
  LoggerFactory.getLogger("logging4s-logback-warmup").info("warmup")

  def touch(): Unit = ()
