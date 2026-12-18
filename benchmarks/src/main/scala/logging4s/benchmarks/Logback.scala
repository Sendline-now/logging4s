package logging4s.benchmarks

import org.slf4j.LoggerFactory
import ch.qos.logback.core.encoder.Encoder
import ch.qos.logback.classic.{Level, Logger}
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.OutputStreamAppender

object Logback:

  def attach(name: String, encoder: Encoder[ILoggingEvent], sink: Sink): Logger =
    val logger  = LoggerFactory.getLogger(name).asInstanceOf[Logger]
    val context = logger.getLoggerContext

    encoder.setContext(context)
    encoder.start()

    val appender = OutputStreamAppender[ILoggingEvent]()
    appender.setContext(context)
    appender.setName(s"$name-sink")
    appender.setEncoder(encoder)
    appender.setOutputStream(sink)
    appender.start()

    logger.detachAndStopAllAppenders()
    logger.addAppender(appender)
    logger.setAdditive(false)
    logger.setLevel(Level.INFO)
    logger
