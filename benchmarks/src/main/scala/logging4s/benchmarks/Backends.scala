package logging4s.benchmarks

import ch.qos.logback.core.encoder.Encoder
import ch.qos.logback.classic.spi.ILoggingEvent
import net.logstash.logback.encoder.LogstashEncoder
import org.apache.logging.log4j.core.config.LoggerConfig
import org.apache.logging.log4j.core.{Filter, LoggerContext}
import org.apache.logging.log4j.{Level as Log4jLevel, LogManager}
import org.apache.logging.log4j.core.appender.OutputStreamAppender
import org.apache.logging.log4j.layout.template.json.JsonTemplateLayout

import logging4s.logback.Logging4sEncoder
import logging4s.core.{Identity, Level, Logging}
import logging4s.core.config.LoggableEncodingConfig
import logging4s.console.{ColorMode, ConsoleConfig, Format, Stream, Threshold}

object Backends:

  val names: List[String] = List("logback-logstash", "logback-logging4s", "log4j2", "console", "slf4j", "logback-fields-only")

  private val template =
    """{"@timestamp":{"$resolver":"timestamp"},"level":{"$resolver":"level","field":"name"},"logger":{"$resolver":"logger","field":"name"},"thread":{"$resolver":"thread","field":"name"},"message":{"$resolver":"message","stringified":true},"data":{"$resolver":"message"}}"""

  private val fieldsOnly = LoggableEncodingConfig(includeValuesInMessage = false)

  def apply(name: String, sink: Sink): Logging[Identity] =
    val logger = s"bench.backend.$name"
    name match
      case "logback-logstash"    => logback(logger, LogstashEncoder(), sink, LoggableEncodingConfig.Default)
      case "logback-logging4s"   => logback(logger, Logging4sEncoder(), sink, LoggableEncodingConfig.Default)
      case "logback-fields-only" => logback(logger, LogstashEncoder(), sink, fieldsOnly)
      case "log4j2"              => log4j2(logger, sink)
      case "console"             => console(logger, sink)
      case "slf4j"               => slf4j(logger, sink)
      case other                 => throw IllegalArgumentException(s"no backend named $other")

  private def logback(name: String, encoder: Encoder[ILoggingEvent], sink: Sink, config: LoggableEncodingConfig): Logging[Identity] =
    import logging4s.logback.LogbackInstances.given

    given LoggableEncodingConfig = config

    Logback.attach(name, encoder, sink): Unit
    Logging.createUnsafe(name)

  private def slf4j(name: String, sink: Sink): Logging[Identity] =
    import logging4s.slf4j.Slf4jInstances.given

    Logback.attach(name, LogstashEncoder(), sink): Unit
    Logging.createUnsafe(name)

  private def console(name: String, sink: Sink): Logging[Identity] =
    import logging4s.console.ConsoleInstances.given

    given ConsoleConfig = ConsoleConfig(Threshold.At(Level.Info), Format.Json, ColorMode.Off, Stream.Stdout, -1)

    System.setOut(sink.printStream)
    Logging.createUnsafe(name)

  private def log4j2(name: String, sink: Sink): Logging[Identity] =
    import logging4s.log4j2.Log4j2Instances.given

    val context = LogManager.getContext(false).asInstanceOf[LoggerContext]
    val config  = context.getConfiguration
    val layout  = JsonTemplateLayout.newBuilder().setConfiguration(config).setEventTemplate(template).build()

    val appender = OutputStreamAppender.createAppender(layout, null: Filter, sink, s"$name-sink", false, false)
    appender.start()
    config.addAppender(appender)

    val logger = LoggerConfig(name, Log4jLevel.INFO, false)
    logger.addAppender(appender, Log4jLevel.INFO, null: Filter)
    config.addLogger(name, logger)
    context.updateLoggers()

    Logging.createUnsafe(name)
  end log4j2
