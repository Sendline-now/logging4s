package logging4s.examples

import scala.util.Try

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder
import cats.data.Kleisli
import cats.effect.{IO, IOApp, IOLocal, LiftIO, MonadCancelThrow, SyncIO}

import logging4s.core.config.*
import logging4s.core.syntax.all.*
import logging4s.core.deriving.MaskMode
import logging4s.core.testing.RecordingLogging
import logging4s.core.{
  Delay,
  JsonString,
  Level,
  LocalContext,
  LogMessage,
  LogRecord,
  Loggable,
  LoggableValue,
  Logging,
  LoggingContext,
  LoggingFactory,
  PlainString,
  Position,
  StructuredJson,
}

object ReadmeSnippets:

  final case class User(id: Int, name: String) derives Loggable
  final case class Order(id: Long, total: BigDecimal) derives Loggable

  final case class Secret(value: String)

  object Secret:
    given Loggable[Secret] = Loggable[String].contramap[Secret](_.value, "secret").redacted()

  final case class Database(uri: String, password: Secret) derives Loggable
  final case class Config(name: String, db: Database) derives Loggable

  val user   = User(1, "John")
  val order  = Order(7, BigDecimal("9.99"))
  val error  = new IllegalStateException("no route")
  val config = Config("merger", Database("mongodb://host/db", Secret("hunter2")))

  def handle(log: Logging[IO], order: Order): IO[Unit] = log.info("handled", order)

  object Readme:

    object QuickStart extends IOApp.Simple:
      import logging4s.cats.CatsInstances.given
      import logging4s.logback.LogbackInstances.given

      def run: IO[Unit] =
        for
          log <- Logging.create[IO]("Main")
          _   <- log.info("user created", User(1, "John"))
        yield ()

    def logging(log: Logging[IO]): List[IO[Unit]] =
      List(
        log.info("order placed", user, order),
        log.info("retrying", 3.asLogValue("attempt")),
        log.error("payment failed", error, order),
        log.info("priced", (currency = "EUR", cents = 1999).asLogValue("price")),
        log.info("config loaded", config.pretty(PrettyStyle.Yaml)),
      )

    def interpolator(using Logging[IO]): IO[Unit] = info"order placed: $order"

    final case class Account(id: Int, card: String, password: String)

    object Account:
      given Loggable[Account] =
        Loggable
          .deriving[Account]
          .hide(_.password)
          .mask(_.card)(MaskMode.KeepLast(4))
          .derived

    def context(log: Logging[IO], local: LocalContext[IO]): IO[Unit] =
      val orders = log.withContextValues("orders".asLogValue("component"))

      local.scoped("r-42".asLogValue("request_id")) {
        handle(orders, order)
      }

  object GettingStarted:

    def byClass(using LoggingFactory, Delay[IO]): IO[Logging[IO]] = Logging.create[IO, ReadmeSnippets.type]

    object OnZio extends zio.ZIOAppDefault:
      import zio.Task
      import logging4s.zio.ZioInstances.given
      import logging4s.logback.LogbackInstances.given

      def run: Task[Unit] =
        for
          log <- Logging.create[Task]("Main")
          _   <- log.info("user created", User(1, "John"))
        yield ()

    object OnKyo extends kyo.KyoApp:
      import logging4s.kyo.KIO
      import logging4s.kyo.KyoInstances.given
      import logging4s.logback.LogbackInstances.given

      run {
        Logging.create[KIO]("Main").map(log => log.info("user created", User(1, "John")))
      }

    object OnRapid:
      import rapid.Task
      import logging4s.rapid.RapidInstances.given
      import logging4s.logback.LogbackInstances.given

      def main(args: Array[String]): Unit =
        Logging.create[Task]("Main").flatMap(log => log.info("user created", User(1, "John"))).sync()

    def withoutEffect(using LoggingFactory): Unit =
      val log = Logging.createUnsafe("Main")
      log.info("user created", User(1, "John"))

    object Codec:
      import logging4s.json.circe.CirceInstances.given

      final case class Order(id: Long, total: BigDecimal)

      object Order:
        given Encoder[Order]  = deriveEncoder
        given Loggable[Order] = Loggable.fromEncoders

    object instances extends logging4s.logback.LogbackInstances, logging4s.cats.CatsInstances, logging4s.json.circe.CirceInstances

  object LoggingGuide:

    def methods(log: Logging[IO], attempt: Int): List[IO[Unit]] =
      List(
        log.info("service started"),
        log.info("order placed", user, order),
        log.info("retrying", 3.asLogValue("attempt")),
        log.error("payment failed", error),
        log.error("payment failed", error, order),
        log.info("collections", List(1, 2), Some(order)),
        log.info("shown differently", order.mapPlain(_.toUpperCase)),
        log.log(if attempt > 3 then Level.Warn else Level.Debug, "retrying", attempt.asLogValue("attempt")),
        log.info("config loaded", config.pretty, 3.asLogValue("replicas")),
        log.info("config loaded", config.asLogValue("merger").pretty),
        log.info(
          """
            |  logo
            |service started""".stripMargin,
          "1.4.2".asLogValue("version"),
          config.pretty,
        ),
      )

    def creating(using LoggingFactory): Unit =
      val byTry: Try[Logging[Try]] = Logging.createTry("name")
      val byEither                 = Logging.createEither("name")
      val byClass                  = Logging.createUnsafe[User]
      byClass.info("created", byTry.isSuccess.asLogValue("try"), byEither.isRight.asLogValue("either"))

    def interpolator(log: Logging[IO], maybe: Option[Order]): List[IO[Unit]] =
      given Logging[IO] = log

      List(
        info"order placed: $order",
        error"payment failed $error",
        info"stored ${user.id} and ${maybe.get}",
      )

    def audit(action: String)(using Logging[IO], Position): IO[Unit] =
      Logging[IO].info("audit", action.asLogValue("action"))

  object ContextGuide:
    import logging4s.cats.IOLocalContext
    import logging4s.zio.ZioLoggingContext
    import logging4s.cats.CatsInstances.given

    def onLogger(using LoggingFactory): IO[Logging[IO]] =
      val context = LoggingContext("orders".asLogValue("component"), 3.asLogValue("shard"))
      Logging.create[IO]("OrderService", context)

    def onEffect(requestId: String)(using LoggingFactory): IO[Unit] =
      for
        local <- IOLocalContext.make
        base  <- Logging.create[IO]("OrderService")
        log    = Logging.contextual(base)(using local)
        _     <- local.scoped(requestId.asLogValue("request_id")) {
                   handle(log, order)
                 }
      yield ()

    def shared(ioLocal: IOLocal[LoggingContext]): LocalContext[IO] = IOLocalContext.from(ioLocal)

    def lifted[F[*]: {LiftIO, MonadCancelThrow}](ioLocal: IOLocal[LoggingContext]): (F[LocalContext[F]], LocalContext[F]) =
      (IOLocalContext.lifted[F], IOLocalContext.lift[F](ioLocal))

    def onZio(base: Logging[zio.Task], requestId: String): zio.Task[Unit] =
      import logging4s.zio.ZioInstances.given

      val log = Logging.contextual(base)

      ZioLoggingContext.scoped(requestId.asLogValue("request_id")) {
        log.info("handled", order)
      }

    def onKyo(base: Logging[logging4s.kyo.KIO], requestId: String): logging4s.kyo.KIO[Unit] =
      import logging4s.kyo.KyoInstances.given

      val log = Logging.contextual(base)

      logging4s.kyo.KyoLoggingContext.scoped(requestId.asLogValue("request_id")) {
        log.info("handled", order)
      }

  object LoggableGuide:

    final case class Point(x: Int, y: Int) derives Loggable
    final case class Address(city: String, zip: String) derives Loggable
    final case class Customer(name: String, address: Address) derives Loggable
    final case class Box[A](value: A) derives Loggable

    enum Payment derives Loggable:
      case Card(last4: String)
      case Cash

    val renamed: Loggable[User] = Loggable.derived[User]("account")

    final case class Money(cents: Long)

    given Loggable[Money] =
      Loggable.make(m => JsonString(m.cents.toString), m => PlainString(s"$$${m.cents / 100.0}"))

    final case class UserId(value: Int)
    given Loggable[UserId] = Loggable[Int].contramap(_.value, "user_id")

    final case class Password(value: String)
    given Loggable[Password] = Loggable[String].contramap[Password](_.value, "password").redacted()

    final case class Account(id: Int, email: String, password: String, address: Address)

    object Account:
      given Loggable[Account] =
        Loggable
          .deriving[Account]
          .hide(_.password)
          .mask(_.email)(MaskMode.KeepLast(4))
          .rename(_.id, "account_id")
          .unembed(_.address)
          .derived

    def log(log: Logging[IO]): IO[Unit] =
      log.info(
        "all of them",
        Point(1, 2),
        Customer("John", Address("Rome", "00118")),
        Box(1),
        Payment.Card("4242"),
        Money(1999),
        UserId(1),
        Password("hunter2"),
        Account(1, "john@host.com", "hunter2", Address("Rome", "00118")),
        (currency = "EUR", cents = 1999).asLogValue("price"),
      )

  object SecretsGuide:

    def connecting(log: Logging[IO]): IO[Unit] =
      log.info("connecting", Database("mongodb://host/db", Secret("hunter2")))

  object ConfigurationGuide:

    object LoggingConfig:
      given LoggableEncodingConfig =
        LoggableEncodingConfig(
          keyNameStyle = KeyNameStyle.CamelCase,
          plainValuesStyle = PlainValuesStyle.Logfmt,
        )

  object BackendsGuide:

    final class PrintlnLogging[F[*]: Delay](name: String, context: LoggingContext)(using LoggableEncodingConfig) extends Logging[F]:
      private val own = LogRecord.context(Nil, context)

      def withContext(more: LoggingContext): Logging[F] = PrintlnLogging(name, LogRecord.context(own.values, more))
      def enabled(level: Level): Boolean                = level.enabledAt(Level.Info)
      def unit: F[Unit]                                 = Delay[F].unit

      def emit(level: Level, message: String, cause: Option[Throwable], values: Seq[LoggableValue])(using position: Position): F[Unit] =
        if !enabled(level)
        then unit
        else
          Delay[F].delay {
            val record = LogRecord.prepare(own.values, values, position, LogRecord.ReservedKeys)
            val text   = LogMessage.render(message, cause, record.values)
            println(StructuredJson.line(Seq("level" -> level.toString, "logger" -> name, "message" -> text), record.structured))
          }

    given LoggableEncodingConfig => LoggingFactory:
      def create[F[*]: Delay](name: String, context: LoggingContext): F[Logging[F]] =
        Delay[F].delay(PrintlnLogging(name, context))

  object RuntimesGuide:

    type RequestId = String
    type App[A]    = Kleisli[IO, RequestId, A]

    def lifted(log: Logging[IO]): Logging[App] =
      log.mapK[App]([A] => (fa: IO[A]) => Kleisli.liftF[IO, RequestId, A](fa))

    object Blocking:
      import logging4s.cats.CatsInstances.given

      given Delay[IO] = new:
        override def delay[A](a: => A): IO[A] = IO.blocking(a)
        override val unit: IO[Unit]           = IO.unit

      val selected: Delay[IO]     = Delay[IO]
      val imported: Delay[SyncIO] = Delay[SyncIO]

  object TestingGuide:

    def service(log: Logging[Try]): Try[Unit] = log.info("user created", "John".asLogValue("user_name"))

    def recorded: Boolean =
      val log = RecordingLogging[Try]()
      service(log): Unit

      log.recorded.map(_.message) == Seq("user created") &&
      log.recorded.head.jsonOf("user_name").contains("\"John\"") &&
      log.recorded.head.plainOf("user_name").contains("John")
