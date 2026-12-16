# Logging

[← back to the README](../README.md) · [all guides](README.md)

```scala
import logging4s.core.syntax.all.*

for
  log <- Logging.create[IO]("OrderService")
  _   <- log.info("service started")
  _   <- log.info("order placed", user, order)                   // any number of values
  _   <- log.info("retrying", 3.asLogValue("attempt"))           // under a key you choose
  _   <- log.error("payment failed", error)                      // with a cause
  _   <- log.error("payment failed", error, order)               // with a cause and values
yield ()
```

There is one such method for each level: `error`, `warn`, `info`, `debug` and `trace`. Each value is written twice: as a
structured field, and as readable text after the message.

* [Creating a logger](#creating-a-logger)
* [The message is static](#the-message-is-static)
* [Values and their keys](#values-and-their-keys)
* [The interpolator](#the-interpolator)
* [Levels](#levels)
* [The call site](#the-call-site)
* [Multi-line values](#multi-line-values)
* [When a value fails to render](#when-a-value-fails-to-render)
* [When values are rendered](#when-values-are-rendered)

## Creating a logger

| Call | Result |
| --- | --- |
| `Logging.create[F]("name")` | `F[Logging[F]]` |
| `Logging.create[F, Service]` | the same, named after the class |
| `Logging.createTry("name")` | `Try[Logging[Try]]` |
| `Logging.createEither("name")` | `Either[Throwable, Logging[…]]` |
| `Logging.createUnsafe("name")` | a `Logging[Identity]`, whose methods write at once and return `Unit` |

All of them also take a [`LoggingContext`](context.md) whose values go on every record, and all but the first two lines
of the table also have the form that takes a class: `Logging.createUnsafe[Service]`.

## The message is static

`log.info(s"user $name created")` does not compile. A message with values inside is different for every record, so a
search or an alert cannot group by it. Pass the values as values, or use [the interpolator](#the-interpolator), which
takes them out of the text for you. The check covers `s"…"`, `f"…"` and `raw"…"` with at least one hole.

The message is written as you gave it, line breaks included. Control characters inside *values* are escaped; see
[Log forging](secrets.md#log-forging).

## Values and their keys

Anything with a [`Loggable`](loggable.md) can be passed as it is: `user`, `List(1, 2)`, `Some(order)`. It logs under the
key of its `Loggable`, such as `user`, `ints` or `order`. No `import scala.language.implicitConversions` is needed.

These helpers come from `logging4s.core.syntax.loggable.*`, or from `all.*`:

| Helper | What it does |
| --- | --- |
| `order.asLogValue("key")` | picks the key |
| `order.asLogValue` | keeps the key of the `Loggable` |
| `order.pretty` | [several lines](#multi-line-values) below the message |
| `order.mapPlain(f)` | changes the message text only, not the field |
| `order.withKey("key")` | for a type that has a `JsonEncoder` and a `PlainEncoder` but no `Loggable` |

`withKey` builds a `Loggable` on each call. For a type you log often, define `given Loggable[A] = Loggable.fromEncoders`
once and use `asLogValue`.

A record never carries a key twice:

* a value of the call replaces a value of the [context](context.md) with the same key;
* two values in one call that share a key are both kept, the second as `key_2`;
* a value named like a field of the record itself (`level`, `message`, `logger`, `thread`, `stack_trace`, …) gets a
  suffix too, `level_2`.

Keys are compared as they are written, so under the default `SnakeCase` style `userId` and `user_id` are one key.

## The interpolator

```scala
import logging4s.core.syntax.logging.*

given Logging[IO] = log

info"order placed: $order"    // log.info("order placed", order.asLogValue("order"))
error"payment failed $error"  // log.error("payment failed", error)
```

The text around the holes becomes the message, and each hole becomes a value. Its key depends on what you put in:

| Hole | Key |
| --- | --- |
| a name, `$order` | `order` |
| a path from a name, `${user.id}`, `${items.size}` | the path joined, `user_id`, `items_size` |
| a path that ends in `get`, `head`, `last` or `_1`, as in `${maybe.get}` | the key of the value's `Loggable` |
| any other expression, `${compute()}`, `${Point(1, 2).x}` | the key of the value's `Loggable` |

A hole whose static type is a `Throwable` becomes the **cause** of the record, so the backend keeps its stack trace.
With several, the last one is the cause and the others stay values. Holes are evaluated once, from left to right.

## Levels

A call below the logger's level does nothing: its values are not evaluated, nothing is rendered, and no effect is
allocated.

The level is checked when the `F[Unit]` is *built*, not when it runs. An action built while `debug` was off stays silent
if you run it after switching `debug` on. Built and run in one place, as in a `for`, this never matters.

When the level is known only at runtime, pass it first:

```scala
log.log(if attempt > 3 then Level.Warn else Level.Debug, "retrying", attempt.asLogValue("attempt"))
```

`log.enabled(Level.Debug)` tells whether a record would be written.

## The call site

Every record has a `source` field with the file name and line of the call, `OrderService.scala:42`. It is a constant the
compiler puts there, so it costs no stack trace walk. Two files of one name in different packages look the same.

The position is the one of the *log call*. If you wrap logging in a helper, every record points at the helper, unless
the helper takes a `Position`:

```scala
def audit(action: String)(using Logging[IO], Position): IO[Unit] =
  Logging[IO].info("audit", action.asLogValue("action")) // source is the caller of audit
```

`includeSourcePosition = false` in the [configuration](configuration.md) leaves the field out.

## Multi-line values

A large value, such as the configuration at startup, is hard to read on one line. `pretty` puts it below the message:

```scala
log.info("config loaded", config.pretty, replicas.asLogValue("replicas"))
```

```
12:00:00.000 INFO  Main - config loaded: replicas -> (3)
config: {
  "name": "merger",
  "db": {
    "uri": "mongodb://host/db",
    "password": "***"
  }
}
```

`config.pretty(PrettyStyle.Yaml)`, with `PrettyStyle` from `logging4s.core.config`, writes YAML instead:

```
config:
  name: merger
  db:
    uri: mongodb://host/db
    password: "***"
```

The block is named after the key of the type. `config.asLogValue("merger").pretty` picks another one.

* **Masks apply, and any JSON library will do.** The block is built from the JSON that the value's `Loggable` renders.
* **The structured field does not change.** `config` stays an object, and a JSON encoder writes the record as one line,
  with the line breaks of the message escaped.
* **`includeValuesInMessage = false`** removes values from the message, these included.
* **A value still cannot forge a line.** Line breaks inside it stay escaped.
* **Use it rarely.** A collector that reads plain text line by line will split the block.

A startup banner needs nothing more than a multi-line message: `log.info("""…""".stripMargin, version, config.pretty)`.

## When a value fails to render

A `Loggable` that throws does not cost you the record. The value, or inside a derived type only the field that failed,
is written as `[failed to render: java.lang.IllegalStateException]`, and the log call succeeds. The message of the error
is left out, since it can quote the value.

This covers rendering. An exception thrown while the arguments of the call are evaluated is yours.

## When values are rendered

Values render when the record is written. With logback the JSON is rendered only when an encoder asks for it, which
behind an `AsyncAppender` is later and on another thread. So log immutable values: an array changed after the call can
show its new content in the JSON and the old one in the message.
