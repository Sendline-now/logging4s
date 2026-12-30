# Getting started

[← back to the README](../README.md) · [all guides](README.md)

This guide installs `logging4s`, walks through the quick start, and shows how to change the runtime, the backend or the
JSON library.

* [Install](#install)
* [The quick start, line by line](#the-quick-start-line-by-line)
* [Where things live](#where-things-live)
* [Another runtime](#another-runtime)
* [Another backend](#another-backend)
* [A JSON library](#a-json-library)
* [One import for everything](#one-import-for-everything)

## Install

Pick one runtime module and one backend module:

```scala
libraryDependencies ++= Seq(
  "now.sendline" %% "logging4s-cats"    % "7.3.0", // or logging4s-zio, logging4s-kyo, logging4s-rapid, logging4s-ox
  "now.sendline" %% "logging4s-logback" % "7.3.0", // or logging4s-log4j2, logging4s-slf4j, logging4s-console
)
```

Both bring `logging4s-core`. A JSON module is optional: `derives Loggable` needs none. Code without an effect type needs
only the backend. The [module table](../README.md#modules) lists every artifact.

Requirements: Scala 3.9 or newer, and JDK 17 or newer. `logging4s-kyo` needs JDK 25, because kyo does,
and `logging4s-ox` needs JDK 21.

## The quick start, line by line

```scala
import cats.effect.{IO, IOApp}

import logging4s.core.{Loggable, Logging}
import logging4s.cats.CatsInstances.given       // the runtime
import logging4s.logback.LogbackInstances.given // the backend

final case class User(id: Int, name: String) derives Loggable

object Main extends IOApp.Simple:
  def run: IO[Unit] =
    for
      log <- Logging.create[IO]("Main")
      _   <- log.info("user created", User(1, "John"))
    yield ()
```

What each part does:

* `CatsInstances.given` selects the runtime. It supplies a `Delay[IO]`, which suspends the write.
* `LogbackInstances.given` selects the backend. It supplies the `LoggingFactory` that creates loggers.
* `derives Loggable` says how a `User` is logged: as `{"id":1,"name":"John"}` in JSON, as `id -> (1), name -> (John)` in
  the message, under the key `user`.
* `Logging.create[IO]("Main")` creates a logger with that name. `Logging.create[IO, Main.type]` takes the name from a
  class.
* `log.info(message, values*)` writes a record. The message stays as you wrote it, followed by the values.

`Logging4sEncoder` in `logback.xml`, shown in the [README](../README.md#quick-start), makes logback write JSON. It is
one of several choices; see [Backends](backends.md#logback).

## Where things live

| Package | What is in it |
| --- | --- |
| `logging4s.core` | `Logging`, `Loggable`, `LoggableValue`, `LoggingContext`, `Level`, `JsonEncoder`, `PlainEncoder`, `JsonString`, `PlainString`, `Delay`, `LoggingFactory` |
| `logging4s.core.syntax` | `all.*`, or its two halves: `loggable.*` (`asLogValue`, `pretty`, `mapPlain`, `withKey`) and `logging.*` (the interpolator) |
| `logging4s.core.config` | `LoggableEncodingConfig`, `KeyNameStyle`, `PlainValuesStyle`, `PlainTupleStyle`, `PrettyStyle` |
| `logging4s.core.deriving` | `MaskMode` |
| `logging4s.core.testing` | `RecordingLogging` |
| `logging4s.logback`, `logging4s.log4j2`, `logging4s.slf4j`, `logging4s.console` | one backend each |
| `logging4s.cats`, `logging4s.zio`, `logging4s.kyo`, `logging4s.rapid`, `logging4s.ox` | one runtime each |
| `logging4s.json.circe`, `logging4s.json.jsoniter`, … | one JSON library each |

## Another runtime

Swap the module and the import. The log calls stay the same.

`ZIO`:

```scala
import zio.{Task, ZIOAppDefault}
import logging4s.zio.ZioInstances.given

object Main extends ZIOAppDefault:
  def run: Task[Unit] =
    for
      log <- Logging.create[Task]("Main")
      _   <- log.info("user created", User(1, "John"))
    yield ()
```

`Kyo`, where `KIO[A]` is `A < Sync`:

```scala
import kyo.KyoApp
import logging4s.kyo.KIO
import logging4s.kyo.KyoInstances.given

object Main extends KyoApp:
  run {
    Logging.create[KIO]("Main").map(log => log.info("user created", User(1, "John")))
  }
```

`rapid`:

```scala
import rapid.Task
import logging4s.rapid.RapidInstances.given

@main def run(): Unit =
  Logging.create[Task]("Main").flatMap(log => log.info("user created", User(1, "John"))).sync()
```

`ox`, in direct style:

```scala
import ox.{Ox, OxApp}
import logging4s.ox.Direct
import logging4s.ox.OxInstances.given

object Main extends OxApp.Simple:
  def run(using Ox): Unit =
    val log = Logging.create[Direct]("Main")
    log.info("user created", User(1, "John"))
```

No effect type, with no runtime module:

```scala
val log = Logging.createUnsafe("Main")

log.info("user created", User(1, "John"))
```

[Runtimes](runtimes.md) has the details.

## Another backend

Swap the module and the import: `logging4s.log4j2.Log4j2Instances.given`, `logging4s.slf4j.Slf4jInstances.given` or
`logging4s.console.ConsoleInstances.given`. The console backend writes JSON to stdout with no further setup, so it is
the shortest way to see a structured record. `log4j2` needs a [template](backends.md#log4j2) to show both the message
and the values.

## A JSON library

When a type already has a codec, log it through the codec instead of deriving a second description. Add the module,
import its instances, and use `fromEncoders`:

```scala
import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder

import logging4s.json.circe.CirceInstances.given

final case class Order(id: Long, total: BigDecimal)

object Order:
  given Encoder[Order]  = deriveEncoder
  given Loggable[Order] = Loggable.fromEncoders
```

| You have | Module | Import |
| --- | --- | --- |
| a `circe` `Encoder` | `logging4s-circe` | `logging4s.json.circe.CirceInstances.given` |
| a `jsoniter-scala` `JsonValueCodec` | `logging4s-jsoniter` | `logging4s.json.jsoniter.JsoniterInstances.given` |
| a `zio-json` `JsonEncoder` | `logging4s-zio-json` | `logging4s.json.zio.ZioJsonInstances.given` |
| a `play-json` `Writes` | `logging4s-play-json` | `logging4s.json.play.PlayJsonInstances.given` |
| a `spray-json` `JsonWriter` | `logging4s-spray-json` | `logging4s.json.spray.SprayJsonInstances.given` |
| `json4s` `Formats` | `logging4s-json4s` | `logging4s.json.json4s.Json4sInstances.given` |
| an `argonaut` `EncodeJson` | `logging4s-argonaut` | `logging4s.json.argonaut.ArgonautInstances.given` |
| a `borer` `Encoder` | `logging4s-borer` | `logging4s.json.borer.BorerInstances.given` |
| a `upickle` `Writer` | `logging4s-upickle` | `logging4s.json.upickle.UpickleInstances.given` |
| a `weepickle` `From` | `logging4s-weepickle` | `logging4s.json.weepickle.WeepickleInstances.given` |
| a `fabric` `RW` | `logging4s-fabric` | `logging4s.json.fabric.FabricInstances.given` |

See [From an existing codec](loggable.md#from-an-existing-codec).

## One import for everything

Every `*Instances` object is also a trait, so an application can combine its modules once:

```scala
object instances extends LogbackInstances, CatsInstances, CirceInstances
```

`import instances.given` then replaces the three imports.

## Next

* [Logging](logging.md): keys, levels, the interpolator.
* [Loggable](loggable.md): how your types render.
* [Context](context.md): a request id on every record.
* [Configuration](configuration.md): key names and message styles.
