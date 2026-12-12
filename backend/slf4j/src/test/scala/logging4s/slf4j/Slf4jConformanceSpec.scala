package logging4s.slf4j

import scala.util.Try

import org.slf4j.LoggerFactory
import ch.qos.logback.core.read.ListAppender
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.{Level as LogbackLevel, Logger as LogbackLogger}

import logging4s.core.{Delay, Identity, Logging, LoggingContext}
import logging4s.core.conformance.{BackendConformance, CapturedRecord}

import Slf4jInstances.given

import scala.jdk.CollectionConverters.given

class Slf4jConformanceSpec extends BackendConformance:

  Slf4jWarmup.touch()

  override def backendName: String = "slf4j"

  override def atInfo(loggerName: String)(using Delay[Identity]): Logging[Identity] =
    LoggerFactory.getLogger(loggerName).asInstanceOf[LogbackLogger].setLevel(LogbackLevel.INFO)
    Logging.create[Identity](loggerName)

  override def capture(loggerName: String, context: LoggingContext)(run: Logging[Try] => Unit): CapturedRecord =
    val logbackLogger = LoggerFactory.getLogger(loggerName).asInstanceOf[LogbackLogger]
    val appender      = new ListAppender[ILoggingEvent]()

    logbackLogger.setLevel(LogbackLevel.TRACE)
    logbackLogger.setAdditive(false)
    appender.setContext(logbackLogger.getLoggerContext)
    appender.start()

    logbackLogger.addAppender(appender)
    try run(Logging.createTry(loggerName, context).get)
    finally
      appender.stop()
      logbackLogger.detachAppender(appender)

    val event = appender.list.get(0)
    CapturedRecord(event.getFormattedMessage, event.getKeyValuePairs.asScala.toList.map(pair => pair.key -> pair.value.toString))
