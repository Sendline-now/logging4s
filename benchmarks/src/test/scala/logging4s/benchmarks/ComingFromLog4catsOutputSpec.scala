package logging4s.benchmarks

import org.slf4j.{LoggerFactory, MDC}
import cats.effect.{IO, SyncIO}
import cats.syntax.all.*
import io.circe.Json
import io.circe.parser.parse
import ch.qos.logback.core.encoder.Encoder
import ch.qos.logback.classic.{Level, Logger, LoggerContext}
import ch.qos.logback.classic.spi.ILoggingEvent
import net.logstash.logback.encoder.LogstashEncoder
import org.typelevel.log4cats.slf4j.Slf4jLogger
import ch.qos.logback.classic.encoder.PatternLayoutEncoder
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import org.typelevel.log4cats.{LoggerName, StructuredLogger}

import logging4s.cats.IOLocalContext
import logging4s.core.syntax.all.*
import logging4s.logback.Logging4sEncoder
import logging4s.core.config.LoggableEncodingConfig
import logging4s.core.{Level as LogLevel, Logging}
import logging4s.cats.CatsInstances.given
import logging4s.logback.LogbackInstances.given
import logging4s.benchmarks.ComingFromLog4catsSpec.{After, Before, Kept, Together, examples}

import cats.effect.unsafe.implicits.global

object ComingFromLog4catsOutputSpec:

  private val volatile = List("@timestamp", "@version", "level_value", "thread_name", "stack_trace")

  def shown(line: String): Json =
    val json = parse(line).toTry.get.mapObject(fields => volatile.foldLeft(fields)(_.remove(_)))
    json.mapObject(fields => if fields.contains("source") then fields.add("source", Json.fromString("Orders.scala:42")) else fields)

  def raw(name: String, encoder: Encoder[ILoggingEvent] = LogstashEncoder())(run: => Unit): List[String] =
    val sink = Sink()
    Logback.attach(name, encoder, sink): Unit
    sink.record(run)

  def written(name: String, encoder: Encoder[ILoggingEvent] = LogstashEncoder())(run: => Unit): List[Json] =
    raw(name, encoder)(run).map(shown)

  def json(line: String): Json = parse(line).toTry.get

  final class Outer:
    final class Inner:
      val log4cats: String = summon[LoggerName].value

    val inner: Inner = Inner()

end ComingFromLog4catsOutputSpec

final class ComingFromLog4catsOutputSpec extends AnyWordSpec, Matchers:
  import ComingFromLog4catsOutputSpec.*

  LogbackWarmup.touch()

  private val failure = IllegalStateException("card declined")
  private val old     = Before.Order(7, "ann", 1999)
  private val order   = After.Order(7, "ann", 1999)

  private def before(program: StructuredLogger[IO] => IO[Unit]): List[Json] =
    written("orders")(Before.create(program).unsafeRunSync())

  private def after(program: Logging[IO] => IO[Unit]): List[Json] =
    written("orders")(After.create(program).unsafeRunSync())

  private def mdc[A](key: String, value: String)(run: => A): A =
    MDC.put(key, value)
    try run
    finally MDC.remove(key)

  "the guide's records" should {

    "be the ones log4cats writes" in {
      examples("json log4cats").flatMap(_.linesIterator).map(json) shouldBe List(
        before(Before.placed(_, old)),
        before(Before.whole(_, old)),
        before(Before.failed(_, old, failure)),
      ).flatten
    }

    "be the ones logging4s writes" in {
      examples("json logging4s").flatMap(_.linesIterator).map(json) shouldBe List(
        after(After.placed(_, order)),
        after(After.whole(_, order)),
        after(After.failed(_, order, failure)),
      ).flatten
    }

    "carry one request id in both libraries" in {
      val records = written("orders")(Together.request("r-42").unsafeRunSync())

      records should have size 2
      records.map(_.hcursor.get[String]("request_id")) shouldBe List(Right("r-42"), Right("r-42"))
    }
  }

  "the settings of the guide" should {
    import Kept.given

    "write the same record as log4cats when the values are strings" in {
      val name     = "kept.placed"
      val log4cats =
        written(name)(Slf4jLogger.getLoggerFromName[IO](name).info(Map("orderId" -> "7", "customer" -> "ann"))("order placed").unsafeRunSync())
      val log      = Logging.create[IO](name).unsafeRunSync()

      written(name)(log.info("order placed", 7.toString.asLogValue("orderId"), "ann".asLogValue("customer")).unsafeRunSync()) shouldBe log4cats
    }

    "still describe a cause in the message" in {
      val log = Logging.create[IO]("kept.failed").unsafeRunSync()

      written("kept.failed")(log.error("payment failed", failure).unsafeRunSync()).flatMap(_.hcursor.get[String]("message").toOption) shouldBe List(
        "payment failed: class=java.lang.IllegalStateException, message=card declined"
      )
    }
  }

  "logging4s by default" should {
    val name = "defaults"
    val log  = Logging.createUnsafe(name)

    "rewrite a key to snake case" in {
      written(name)(log.info("m", 7.asLogValue("orderId"), "r".asLogValue("X-Request-Id"))).head.asObject.get.keys should contain allOf (
        "order_id",
        "x_request_id",
      )
    }

    "give a value named like a field of the record a suffix" in {
      written(name)(log.info("m", "t-1".asLogValue("thread"), "web".asLogValue("source"))).head.asObject.get.keys should contain allOf (
        "thread_2",
        "source",
        "source_2",
      )
    }

    "write an absent value as null, and leave it out when asked to" in {
      written(name)(log.info("m", Option.empty[Int].asLogValue("coupon"))).head.hcursor.downField("coupon").focus shouldBe Some(Json.Null)

      given LoggableEncodingConfig = LoggableEncodingConfig(omitAbsentValues = true)
      val omitting                 = Logging.createUnsafe(name)
      written(name)(omitting.info("m", Option.empty[Int].asLogValue("coupon"))).head.asObject.get.keys should not contain "coupon"
    }
  }

  "the MDC" should {

    "be replaced by log4cats for the record and restored after it, and left alone by logging4s" in {
      val name     = "mdc.thread"
      val log4cats = Slf4jLogger.getLoggerFromName[SyncIO](name).addContext(Map("component" -> "orders"))
      val log      = Logging.create[SyncIO](name).unsafeRunSync()

      val records = mdc("tenant", "acme") {
        written(name) {
          log4cats.info("old").unsafeRunSync()
          MDC.get("tenant") shouldBe "acme"
          log.info("new").unsafeRunSync()
        }
      }

      records.map(_.hcursor.get[String]("tenant").toOption) shouldBe List(None, Some("acme"))
    }

    "hold the context of log4cats and not the values of logging4s, as a pattern shows" in {
      def pattern: PatternLayoutEncoder =
        val encoder = PatternLayoutEncoder()
        encoder.setPattern("[%X{request_id}] [%marker] %msg%n")
        encoder

      val name = "mdc.pattern"

      raw(name, pattern)(Slf4jLogger.getLoggerFromName[SyncIO](name).info(Map("request_id" -> "r-42"))("placed").unsafeRunSync()) shouldBe List(
        "[r-42] [] placed"
      )

      raw(name, pattern)(Logging.createUnsafe(name).info("placed", "r-42".asLogValue("request_id")))
        .map(_.replaceAll("source=\"[^\"]*\"", "source")) shouldBe List(
        "[] [request_id=\"r-42\", source] placed: request_id -> (r-42)"
      )
    }

    "repeat a key that is also a value under LogstashEncoder, and not under Logging4sEncoder" in {
      val name = "mdc.twice"
      val log  = Logging.createUnsafe(name)

      def times(encoder: Encoder[ILoggingEvent]): Int =
        "\"request_id\":".r.findAllIn(mdc("request_id", "a")(raw(name, encoder)(log.info("m", "b".asLogValue("request_id")))).mkString).size

      times(LogstashEncoder()) shouldBe 2
      times(Logging4sEncoder()) shouldBe 1
    }

    "reach the line through Logging4sEncoder too" in {
      val name = "mdc.encoder"

      written(name, Logging4sEncoder())(
        Slf4jLogger.getLoggerFromName[SyncIO](name).info(Map("order_id" -> "7"))("order placed").unsafeRunSync()
      ).head.asObject.get.toMap.removed("thread") shouldBe json(
        """{"level":"INFO","logger":"mdc.encoder","message":"order placed","order_id":"7"}"""
      ).asObject.get.toMap
    }
  }

  "the interpolator" should {

    "keep the values in the text in log4cats and take them out in logging4s" in {
      before(Before.interpolated(_, old)).flatMap(_.hcursor.get[String]("message").toOption) shouldBe List("order 7 placed")
      after(After.interpolated(_, order)).flatMap(_.hcursor.get[String]("message").toOption) shouldBe List("order placed: order_id -> (7)")
    }

    "make an exception the cause in logging4s only" in {
      val stackTrace = "stack_trace"

      raw("orders") {
        Before.create(Before.interpolatedError(_, failure)).unsafeRunSync()
      }.mkString should not include stackTrace

      raw("orders") {
        After.create(After.interpolatedError(_, failure)).unsafeRunSync()
      }.mkString should include(stackTrace)
    }
  }

  "a level" should {

    "be read when the effect runs in log4cats and when it is built in logging4s" in {
      val name   = "levels"
      val logger = LoggerFactory.getLogger(name).asInstanceOf[Logger]
      val log    = Logging.create[SyncIO](name).unsafeRunSync()

      raw(name) {
        logger.setLevel(Level.INFO)
        val actions = List(Slf4jLogger.getLoggerFromName[SyncIO](name).debug("old"), log.debug("new"))
        logger.setLevel(Level.DEBUG)
        actions.sequence_.unsafeRunSync()
      }.map(line => json(line).hcursor.get[String]("message")) shouldBe List(Right("old"))

      log.enabled(LogLevel.Debug) shouldBe true
    }
  }

  "the name of a nested class" should {
    val log4cats = Outer().inner.log4cats
    val own      = classOf[Outer#Inner].getName

    "have a dot in log4cats and a dollar in logging4s" in {
      log4cats should endWith("ComingFromLog4catsOutputSpec.Outer.Inner")
      own should endWith("ComingFromLog4catsOutputSpec$Outer$Inner")

      val context = LoggerFactory.getILoggerFactory.asInstanceOf[LoggerContext]

      context.exists(own) shouldBe null
      Logging.create[SyncIO, Outer#Inner].unsafeRunSync().info("m").unsafeRunSync()
      context.exists(own) should not be null
    }

    "miss a level that is set on the name with dots" in {
      val context = LoggerFactory.getILoggerFactory.asInstanceOf[LoggerContext]
      context.getLogger(log4cats).setLevel(Level.TRACE)

      context.getLogger(own).getEffectiveLevel should not be Level.TRACE
    }
  }

  "context set twice" should {

    "take the value of the call, then the later context, in both" in {
      val name     = "twice"
      val log4cats = Slf4jLogger.getLoggerFromName[IO](name).addContext(Map("a" -> "1", "b" -> "1")).addContext(Map("b" -> "2", "c" -> "2"))
      val log      = Logging
        .create[IO](name)
        .unsafeRunSync()
        .withContextValues("1".asLogValue("a"), "1".asLogValue("b"))
        .withContextValues("2".asLogValue("b"), "2".asLogValue("c"))

      def fields(records: List[Json]): List[Option[String]] = List("a", "b", "c").map(records.head.hcursor.get[String](_).toOption)

      fields(written(name)(log4cats.info(Map("c" -> "3"))("m").unsafeRunSync())) shouldBe List("1", "2", "3").map(Some(_))
      fields(written(name)(log.info("m", "3".asLogValue("c")).unsafeRunSync())) shouldBe List("1", "2", "3").map(Some(_))
    }
  }

  "a request scope" should {

    "reach a logger the handler already holds" in {
      val name    = "scope"
      val program =
        for
          local <- IOLocalContext.make
          base  <- Logging.create[IO](name)
          _     <- After.request(Logging.contextual(base)(using local), local, "r-42", order)
        yield ()

      written(name)(program.unsafeRunSync()).map(_.hcursor.get[String]("request_id")) shouldBe List(Right("r-42"))
      written(name)(Before.request(Slf4jLogger.getLoggerFromName[IO](name), "r-42", old).unsafeRunSync())
        .map(_.hcursor.get[String]("request_id")) shouldBe List(Right("r-42"))
    }
  }
