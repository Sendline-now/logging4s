<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="logos/logging4s-dark.svg">
    <img src="logos/logging4s-light.svg" alt="logging4s" height="96">
  </picture>
</p>

# logging4s

Structured logging for `Scala 3`. You log your own values, and each one becomes a JSON field of the record and a
readable part of its message.

[![CI](https://github.com/sendline-now/logging4s/actions/workflows/ci.yml/badge.svg)](https://github.com/sendline-now/logging4s/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/now.sendline/logging4s-core_3?color=blue)](https://central.sonatype.com/search?q=logging4s)
[![Scala 3.9](https://img.shields.io/badge/Scala-3.9-blue)](https://www.scala-lang.org/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

If logging4s saves you time, a ⭐ on GitHub helps other Scala developers find it.

The logging backend, the effect runtime and the JSON library are separate modules, each brought in with one `given`
import, and `logging4s-core` depends on none of them.

## What you get

* **Values instead of strings.** `log.info("user created", user)` writes `user` as a JSON object you can search by, and
  adds it to the message for people. The message itself stays constant, so records of one kind group together.
* **One description per type.** `derives Loggable` is enough for a case class, an enum or a sealed trait, with no JSON
  library. A type that already has a codec can log through it: eleven JSON libraries are supported.
* **Your backend.** `logback`, `log4j2`, any `slf4j` provider, or a standalone console backend that needs no logging
  framework and no XML.
* **Your runtime.** `cats-effect`, `ZIO`, `Kyo`, `rapid`, `ox`, or plain code with no effect type.
* **Context that follows the request.** A request id set once appears on every record logged inside the effect, in the
  fibers it starts too.
* **Secrets stay out.** Hide or mask a field by a selector the compiler checks, or redact a type wherever it is logged.
  Line breaks in a value are escaped, so it cannot forge a log line.
* **Cheap when it is off.** A record below the logger's level evaluates none of its arguments and renders nothing. The
  file and line of the call are found at compile time, with no stack trace walk.
* **Tests without a framework.** `RecordingLogging` keeps the records in memory for a test to read.

## Quick start

Add a runtime and a backend. This example uses `cats-effect` and `logback`:

```scala
libraryDependencies ++= Seq(
  "now.sendline" %% "logging4s-cats"    % "7.3.0",
  "now.sendline" %% "logging4s-logback" % "7.3.0"
)
```

A complete application:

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

Logback prints plain text until you configure it. For JSON, put this in `src/main/resources/logback.xml`:

```xml
<configuration>
  <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
    <encoder class="logging4s.logback.Logging4sEncoder"/>
  </appender>
  <root level="INFO">
    <appender-ref ref="STDOUT"/>
  </root>
</configuration>
```

The record, without its `@timestamp`, `logger` and `thread`:

```json
{"level":"INFO","message":"user created: user -> (id -> (1), name -> (John))","user":{"id":1,"name":"John"},"source":"Main.scala:13"}
```

`logging4s` needs Scala 3.9 or newer and JDK 17 or newer (JDK 21 for `logging4s-ox`, JDK 25 for `logging4s-kyo`).
[Getting started](docs/getting-started.md) explains each line, and shows the same program on the other runtimes and
backends.

## A short tour

The snippets below continue the quick start: `log` is the `Logging[IO]`, and `user` and `order` are values whose types
have a `Loggable`. Helpers such as `asLogValue` and `pretty` come from `import logging4s.core.syntax.all.*`.

### Logging

```scala
log.info("order placed", user, order)                    // any number of values
log.info("retrying", 3.asLogValue("attempt"))            // under a key you choose
log.error("payment failed", error, order)                // with the cause and its stack trace
log.info("priced", (currency = "EUR", cents = 1999).asLogValue("price")) // a named tuple needs no declaration
```

With a `given Logging[F]` in scope, an interpolator takes the keys from the names:

```scala
info"order placed: $order" // the same as log.info("order placed", order.asLogValue("order"))
```

More in [Logging](docs/logging.md).

### Your types

```scala
final case class Account(id: Int, card: String, password: String)

object Account:
  given Loggable[Account] =
    Loggable.deriving[Account]
      .hide(_.password)
      .mask(_.card)(MaskMode.KeepLast(4))
      .derived
```

More in [Loggable](docs/loggable.md) and [Secrets](docs/secrets.md).

### Multi-line values

A large value, such as the configuration at startup, reads better below the message line:

```scala
log.info("config loaded", config.pretty(PrettyStyle.Yaml))
```

```
12:00:00.000 INFO  Main - config loaded
config:
  name: merger
  db:
    uri: mongodb://host/db
    password: "***"
```

A JSON encoder still writes this record as one line, with `config` as an object. More in
[Multi-line values](docs/logging.md#multi-line-values).

### Context

```scala
val orders = log.withContextValues("orders".asLogValue("component")) // on every record of this logger

local.scoped("r-42".asLogValue("request_id")) {                      // on every record inside this effect
  handle(order)
}
```

More in [Context](docs/context.md).

### Testing

```scala
val log = RecordingLogging[Try]()
service(log)

log.recorded.map(_.message) shouldEqual Seq("user created")
```

More in [Testing](docs/testing.md).

## Choose a backend

| Module | Values in the output | Import |
| --- | --- | --- |
| `logging4s-logback` | nested JSON, with `Logging4sEncoder` or `LogstashEncoder` | `logging4s.logback.LogbackInstances.given` |
| `logging4s-log4j2` | nested JSON, with `JsonTemplateLayout` | `logging4s.log4j2.Log4j2Instances.given` |
| `logging4s-console` | nested JSON or plain text, written to stdout or stderr with no logging framework | `logging4s.console.ConsoleInstances.given` |
| `logging4s-slf4j` | up to the provider you bind; usually JSON inside a string | `logging4s.slf4j.Slf4jInstances.given` |

The log calls are the same on all four. See [Backends](docs/backends.md).

## Choose a runtime

| Module | Effect | Import |
| --- | --- | --- |
| `logging4s-cats` | any `F` with `cats.effect.kernel.Sync` | `logging4s.cats.CatsInstances.given` |
| `logging4s-zio` | `zio.Task` and `zio.UIO` | `logging4s.zio.ZioInstances.given` |
| `logging4s-kyo` | `A < Sync` | `logging4s.kyo.KyoInstances.given` |
| `logging4s-rapid` | `rapid.Task` | `logging4s.rapid.RapidInstances.given` |
| `logging4s-ox` | direct style, `Ox ?=> A` | `logging4s.ox.OxInstances.given` |
| `logging4s-core` | `Try`, `Either[Throwable, A]`, or no effect at all | none |

See [Runtimes](docs/runtimes.md).

## Documentation

| Guide | What it covers |
| --- | --- |
| [Getting started](docs/getting-started.md) | installing, the quick start line by line, other runtimes, backends and JSON libraries |
| [Coming from log4cats](docs/coming-from-log4cats.md) | the same program in both, one class at a time, what changes for dashboards and searches |
| [Loggable](docs/loggable.md) | deriving, using an existing codec, writing one by hand, per-field policies, the default keys |
| [Logging](docs/logging.md) | the log methods, keys, the interpolator, levels, multi-line values, what happens when a value fails |
| [Context](docs/context.md) | values on every record of a logger, or of an effect and its fibers |
| [Secrets](docs/secrets.md) | hiding, masking and redacting, and where a secret can still get through |
| [Backends](docs/backends.md) | `logback`, `log4j2`, `slf4j` and the console, and writing a backend of your own |
| [Runtimes](docs/runtimes.md) | the four runtimes, code without effects, sinks that block |
| [Configuration](docs/configuration.md) | `LoggableEncodingConfig`: key names, message styles, absent values, sum types |
| [Testing](docs/testing.md) | `RecordingLogging` and `Logging.noop` |

Runnable applications are in [examples/](examples/src/main/scala/logging4s/examples). Other documents:
[CHANGELOG.md](CHANGELOG.md), [COMPATIBILITY.md](COMPATIBILITY.md) (migration guides), [DESIGN.md](DESIGN.md) and
[BENCHMARKS.md](BENCHMARKS.md).

## Modules

Published for `Scala 3.9 LTS` under `now.sendline`:

```scala
"now.sendline" %% "logging4s-<module>" % "7.3.0"
```

| | Module | Notes |
| --- | --- | --- |
| core | `logging4s-core` | `Loggable` and `Logging`; comes with every other module |
| backend | `logging4s-logback` | logback and `logstash-logback-encoder` |
| | `logging4s-log4j2` | the Log4j2 API and `log4j-core`; add `log4j-layout-template-json` for the JSON template |
| | `logging4s-slf4j` | `slf4j-api` 2.x only; bring your own provider |
| | `logging4s-console` | standalone, configured with HOCON |
| runtime | `logging4s-cats` | `cats-effect 3`; message text from `cats.Show`; context in an `IOLocal` |
| | `logging4s-zio` | `ZIO 2`; message text from `zio.prelude.Debug`; context in a `FiberRef` |
| | `logging4s-kyo` | kyo 1.0.0-RC7; message text from `kyo.Render`; context in a `kyo.Local` |
| | `logging4s-rapid` | rapid |
| | `logging4s-ox` | ox; context in a `ForkLocal` |
| json | `logging4s-circe` | `io.circe.Encoder` |
| | `logging4s-jsoniter` | `jsoniter-scala` `JsonValueCodec` |
| | `logging4s-zio-json` | `zio-json` `JsonEncoder` |
| | `logging4s-play-json` | `play-json` `Writes` |
| | `logging4s-spray-json` | `spray-json` `JsonWriter` |
| | `logging4s-json4s` | `json4s` `Formats`, which work by reflection |
| | `logging4s-argonaut` | `argonaut` `EncodeJson` |
| | `logging4s-borer` | `borer` `Encoder` |
| | `logging4s-upickle` | `upickle` `Writer` |
| | `logging4s-weepickle` | `weepickle` `From` |
| | `logging4s-fabric` | `fabric` `RW` |

```mermaid
flowchart LR
  app["your application"] --> core

  subgraph core["logging4s-core"]
    L["Loggable · JsonEncoder · PlainEncoder"]
    G["Logging[F]"]
  end

  B["backend<br/>logback · log4j2 · slf4j · console"] -->|given LoggingFactory| G
  R["runtime<br/>cats-effect · ZIO · Kyo · rapid · ox"] -->|given Delay, PlainEncoder| L
  J["json<br/>circe · jsoniter · …"] -->|given JsonEncoder| L
```

## Compatibility

**Scala.** Every module is built with Scala `3.9 LTS` and needs 3.9 or newer. A project on `3.3 LTS` can use the
`3.0.x` releases of `logging4s` and none later.

**Java.** The artifacts run on JDK 17 or newer, with two exceptions. ox runs on virtual threads, so `logging4s-ox` needs
JDK 21. kyo ships Java 25 class files, so `logging4s-kyo` needs JDK 25 to compile against and to run.

**Versions.** Binary compatibility within a major version is checked by [MiMa](https://github.com/lightbend/mima) on
every build. `logging4s-kyo` sits outside the promise while kyo is on a release candidate.

Since `7.0.0` the library is published under `now.sendline`; before that it was `org.logging4s`. The package is still
`logging4s`.

The version policy, the advisories in old Jackson versions that some JSON libraries bring, and a migration guide for
every major release are in **[COMPATIBILITY.md](COMPATIBILITY.md)**. What changed in each release is in
**[CHANGELOG.md](CHANGELOG.md)**.

## Benchmarks

One JSON log line with five fields, written into a sink that discards it, so the time and memory are the library's
own. Lower is better:

<!-- report:readme -->

| Logger | Time | Memory |
| --- | ---: | ---: |
| Plain SLF4J + Logback | 0.66 µs | 1.14 KB |
| **logging4s**, no effect | 0.98 µs | 2.43 KB |
| scribe | 1.90 µs | 9.43 KB |
| **logging4s**, cats-effect | 1.08 µs | 2.50 KB |
| log4cats, cats-effect | 1.03 µs | 2.49 KB |
| **logging4s**, ZIO | 1.08 µs | 2.74 KB |
| zio-logging, ZIO | 3.43 µs | 13.8 KB |

<!-- /report -->

On ZIO `logging4s` is three times as fast as zio-logging, on cats-effect it is within 5% of log4cats, and plain SLF4J
is about a third faster, because `logging4s` also writes the values into the message by default.

The other operations, the backends, the JSON libraries, the four runtimes and how it was measured:
**[BENCHMARKS.md](BENCHMARKS.md)**.

## Design notes

Four decisions shape the library.

* **[The message is static text](DESIGN.md#the-message-is-static-text)**, so it can serve as a key to group records by.
* **[Values render late, keys early](DESIGN.md#values-render-late-keys-early)**, so a record that is not written costs
  almost nothing.
* **[There is no queue inside](DESIGN.md#writes-are-synchronous)**. A log call writes on the calling thread, and
  asynchrony belongs to your logging framework.
* **[A backend, a runtime and a codec are one `given` each](DESIGN.md#everything-around-the-core-is-a-given)**, so any
  of them can be replaced, by yours too.

The reasons, the costs and the known limitations: **[DESIGN.md](DESIGN.md)**.

## How it compares

- **[log4cats](https://github.com/typelevel/log4cats)** is the Typelevel default: a `cats-effect` logging
  interface over SLF4J that logs a message with an optional map of context. `logging4s` logs values: a `Loggable[A]`
  says once how a type renders, and every call gets structured JSON fields and a readable message from it. It also runs
  on `ZIO`, `Kyo`, `rapid` and `ox`. Both work side by side in one service:
  [Coming from log4cats](docs/coming-from-log4cats.md).
- **[zio-logging](https://github.com/zio/zio-logging)** is native to `ZIO`. `logging4s`'s `ZIO` module gives the
  same `Loggable` model there as in services on other runtimes.
- **[scribe](https://github.com/outr/scribe)** is built for speed and runs on Scala.js and Scala Native too. `logging4s`
  is JVM only.
- **[scala-logging](https://github.com/scala-garden/scala-logging)** is a macro wrapper over SLF4J with no effect type.

## Adopters

- [Sendline](https://sendline.now)

Using logging4s in production? Open a pull request adding your company to this list.

## Contributing

Questions and ideas go to [Discussions](https://github.com/Sendline-now/logging4s/discussions), bugs to
[Issues](https://github.com/Sendline-now/logging4s/issues). PRs are welcome. See
[CONTRIBUTING.md](CONTRIBUTING.md) for how to build the project, run its tests, and where to make changes for
common kinds of contributions. This project follows the [Contributor Covenant](CODE_OF_CONDUCT.md); please
report security issues per [SECURITY.md](SECURITY.md) rather than in a public issue.

## License

Apache 2.0 — see [LICENSE](LICENSE).
