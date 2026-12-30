package logging4s.benchmarks

import java.nio.file.{Files, Path}

import cats.~>
import cats.data.Kleisli
import cats.effect.{IO, Sync}
import org.scalatest.Assertion
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import cats.effect.unsafe.implicits.global

// format: off
object ComingFromLog4catsSpec extends Matchers:

  type App[A] = Kleisli[IO, String, A]

  object Before:
    import org.typelevel.log4cats.{Logger, LoggerFactory, StructuredLogger}
    import org.typelevel.log4cats.noop.NoOpLogger
    import org.typelevel.log4cats.slf4j.{Slf4jFactory, Slf4jLogger}
    import org.typelevel.log4cats.testing.StructuredTestingLogger

    final case class Order(
        id: Long,
        customer: String,
        total: Int,
    )

    given LoggerFactory[IO] = Slf4jFactory.create[IO]

    def create(program: StructuredLogger[IO] => IO[Unit]): IO[Unit] =
      for
        log <- LoggerFactory[IO].fromName("orders")
        _   <- program(log)
      yield ()

    def placed(log: StructuredLogger[IO], order: Order): IO[Unit] =
      log.info(
        Map(
          "order_id" -> order.id.toString,
          "customer" -> order.customer,
          "total"    -> order.total.toString,
        )
      )("order placed")

    def whole(log: StructuredLogger[IO], order: Order): IO[Unit] =
      log.info(
        Map("order" -> order.toString)
      )("order placed")

    def failed(log: StructuredLogger[IO], order: Order, error: Throwable): IO[Unit] =
      log.error(
        Map("order_id" -> order.id.toString),
        error,
      )("payment failed")

    def component(log: StructuredLogger[IO]): StructuredLogger[IO] =
      log.addContext(Map("component" -> "orders"))

    def handle(log: StructuredLogger[IO], order: Order): IO[Unit] = placed(log, order)

    def request(log: StructuredLogger[IO], id: String, order: Order): IO[Unit] =
      val scoped = log.addContext(Map("request_id" -> id))

      handle(scoped, order)

    def interpolated(log: Logger[IO], order: Order): IO[Unit] =
      import org.typelevel.log4cats.syntax.*

      given Logger[IO] = log

      info"order ${order.id} placed"

    def interpolatedError(log: Logger[IO], error: Throwable): IO[Unit] =
      import org.typelevel.log4cats.syntax.*

      given Logger[IO] = log

      error"payment failed $error"

    def lifted(using Logger[IO]): Logger[App] = Logger[App]

    def calls[F[_]: Sync](lift: F ~> App): List[Any] =
      val log = Slf4jLogger.getLogger[F]

      List(
        Slf4jLogger.fromName[F]("orders"),
        Slf4jFactory.create[F].getLogger,
        log.isDebugEnabled,
        log.mapK(lift),
        log.withModifiedString(_.trim),
        Slf4jLogger.getLoggerFromBlockingSlf4j[F](org.slf4j.LoggerFactory.getLogger("orders")),
        LoggerFactory[IO].addContext(Map("k" -> "v")),
        NoOpLogger[F],
      )

    def test(order: Order): IO[Assertion] =
      val log = StructuredTestingLogger.impl[IO]()

      for
        _      <- placed(log, order)
        logged <- log.logged
      yield
        logged.head.message shouldBe "order placed"
        logged.head.ctx("order_id") shouldBe "7"
  end Before

  object After:
    import logging4s.core.{Level, Loggable, LocalContext, Logging, LoggingContext}
    import logging4s.core.syntax.all.*
    import logging4s.core.testing.RecordingLogging
    import logging4s.cats.CatsInstances.given
    import logging4s.logback.LogbackInstances.given

    final case class Order(
        id: Long,
        customer: String,
        total: Int,
    ) derives Loggable

    def create(program: Logging[IO] => IO[Unit]): IO[Unit] =
      for
        log <- Logging.create[IO]("orders")
        _   <- program(log)
      yield ()

    def placed(log: Logging[IO], order: Order): IO[Unit] =
      log.info(
        "order placed",
        order.id.asLogValue("order_id"),
        order.customer.asLogValue("customer"),
        order.total.asLogValue("total"),
      )

    def whole(log: Logging[IO], order: Order): IO[Unit] =
      log.info("order placed", order)

    def failed(log: Logging[IO], order: Order, error: Throwable): IO[Unit] =
      log.error(
        "payment failed",
        error,
        order.id.asLogValue("order_id"),
      )

    def component(log: Logging[IO]): Logging[IO] =
      log.withContextValues("orders".asLogValue("component"))

    def handle(log: Logging[IO], order: Order): IO[Unit] = placed(log, order)

    def request(log: Logging[IO], local: LocalContext[IO], id: String, order: Order): IO[Unit] =
      local.scoped(id.asLogValue("request_id")) {
        handle(log, order)
      }

    def interpolated(log: Logging[IO], order: Order): IO[Unit] =
      given Logging[IO] = log

      info"order ${order.id} placed"

    def interpolatedError(log: Logging[IO], error: Throwable): IO[Unit] =
      given Logging[IO] = log

      error"payment failed $error"

    def lifted(log: Logging[IO]): Logging[App] =
      log.mapK([A] => (fa: IO[A]) => Kleisli.liftF[IO, String, A](fa))

    def calls[F[*]: Sync](log: Logging[F], lift: F ~> App): List[Any] =
      List(
        Logging.create[F]("orders"),
        Logging.create[F, Order],
        Logging.create[F]("orders", LoggingContext("v".asLogValue("k"))),
        log.enabled(Level.Debug),
        log.mapK([A] => (fa: F[A]) => lift(fa)),
        Logging.noop[F],
      )

    def test(order: Order): IO[Assertion] =
      val log = RecordingLogging[IO]()

      placed(log, order).map { _ =>
        log.recorded.head.message shouldBe "order placed"
        log.recorded.head.jsonOf("order_id") shouldBe Some("7")
      }
  end After

  object Together:
    import org.typelevel.log4cats.StructuredLogger
    import org.typelevel.log4cats.slf4j.Slf4jFactory

    import logging4s.cats.IOLocalContext
    import logging4s.core.Logging
    import logging4s.core.syntax.all.*
    import logging4s.cats.CatsInstances.given
    import logging4s.logback.LogbackInstances.given

    def handleOld(log: StructuredLogger[IO]): IO[Unit] = log.info("old")
    def handleNew(log: Logging[IO]): IO[Unit]          = log.info("new")

    def request(id: String): IO[Unit] =
      for
        old   <- Slf4jFactory.create[IO].fromName("orders")
        base  <- Logging.create[IO]("orders") // the same logback logger
        local <- IOLocalContext.make
        log    = Logging.contextual(base)(using local)
        _     <- local.scoped(id.asLogValue("request_id")) {
                   handleOld(old.addContext(Map("request_id" -> id))) *>
                     handleNew(log)
                 }
      yield ()
  end Together

  object Kept:
    import logging4s.core.config.{KeyNameStyle, LoggableEncodingConfig}

    given LoggableEncodingConfig =
      LoggableEncodingConfig(
        keyNameStyle = KeyNameStyle.AsIs,
        includeValuesInMessage = false,
        includeSourcePosition = false,
      )
  end Kept
  // format: on

  private val root: Path =
    Iterator.iterate(Path.of("").toAbsolutePath)(_.getParent).find(directory => Files.exists(directory.resolve("docs/coming-from-log4cats.md"))).get

  private val spec  = root.resolve("benchmarks/src/test/scala/logging4s/benchmarks/ComingFromLog4catsSpec.scala")
  private val guide = root.resolve("docs/coming-from-log4cats.md")

  private def lines(text: String): List[String] = text.linesIterator.map(_.trim).filter(_.nonEmpty).toList

  private def program(name: String): List[String] =
    lines(Files.readString(spec)).dropWhile(_ != s"object $name:").takeWhile(_ != s"end $name")

  def examples(tag: String): List[String] =
    raw"(?s)```$tag\r?\n(.*?)```".r.findAllMatchIn(Files.readString(guide)).map(_.group(1)).toList

  def missing(tag: String, name: String): List[String] =
    examples(tag).flatMap(_.split(raw"\r?\n\r?\n")).filterNot(part => program(name).containsSlice(lines(part)))

end ComingFromLog4catsSpec

final class ComingFromLog4catsSpec extends AnyWordSpec, Matchers:
  import ComingFromLog4catsSpec.*

  "the guide's examples" should {

    "come in pairs" in {
      examples("scala log4cats") should not be empty
      examples("scala log4cats") should have size examples("scala logging4s").size
    }

    "be the log4cats code compiled here" in {
      missing("scala log4cats", "Before") shouldBe empty
    }

    "be the logging4s code compiled here" in {
      missing("scala logging4s", "After") shouldBe empty
    }

    "be the code of both compiled here" in {
      examples("scala together") should not be empty
      missing("scala together", "Together") shouldBe empty
    }

    "be the settings compiled here" in {
      examples("scala kept") should have size 1
      missing("scala kept", "Kept") shouldBe empty
    }

    "pass as tests" in {
      Before.test(Before.Order(7, "ann", 1999)).unsafeRunSync()
      After.test(After.Order(7, "ann", 1999)).unsafeRunSync()
    }
  }
