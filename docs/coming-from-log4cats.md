# Coming from log4cats

[← back to the README](../README.md) · [all guides](README.md)

`log4cats` and `logging4s` both write through SLF4J. A service can use them side by side with one `logback.xml`, one
encoder and the same logger names, and move a class at a time.

The calls are easy to translate. The part that needs care is what reads the log: by default the message text, the type
of a field and the spelling of some keys change. Read
[Dashboards, alerts and searches](#dashboards-alerts-and-searches) before anything else.

This page was checked against `log4cats` 2.8.0, with `log4cats-slf4j`, logback and `LogstashEncoder`.

* [Side by side](#side-by-side)
* [Before you start](#before-you-start)
* [One class at a time](#one-class-at-a-time)
* [Dashboards, alerts and searches](#dashboards-alerts-and-searches)
* [The MDC](#the-mdc)
* [The calls](#the-calls)
* [What behaves differently](#what-behaves-differently)
* [Tests](#tests)

## Side by side

The same small program in both libraries. The JSON is what `LogstashEncoder` writes for it, without the timestamp, the
thread, the numeric level and the stack trace.

### Creating a logger

The backend is a `LoggerFactory` in one and two `given` imports in the other:

<table>
<tr><th width="50%">log4cats</th><th width="50%">logging4s</th></tr>
<tr><td valign="top">

```scala log4cats
given LoggerFactory[IO] = Slf4jFactory.create[IO]

for
  log <- LoggerFactory[IO].fromName("orders")
  _   <- program(log)
yield ()
```

</td><td valign="top">

```scala logging4s
import logging4s.cats.CatsInstances.given
import logging4s.logback.LogbackInstances.given

for
  log <- Logging.create[IO]("orders")
  _   <- program(log)
yield ()
```

</td></tr>
</table>

### Fields and whole values

`log4cats` takes a map of strings. In `logging4s` a field is a value of any type with a `Loggable`, and it keeps its
JSON type. A type that `derives Loggable` can be logged as it is, and becomes an object:

<table>
<tr><th width="50%">log4cats</th><th width="50%">logging4s</th></tr>
<tr><td valign="top">

```scala log4cats
log.info(
  Map(
    "order_id" -> order.id.toString,
    "customer" -> order.customer,
    "total"    -> order.total.toString,
  )
)("order placed")

log.info(
  Map("order" -> order.toString)
)("order placed")
```

</td><td valign="top">

```scala logging4s
log.info(
  "order placed",
  order.id.asLogValue("order_id"),
  order.customer.asLogValue("customer"),
  order.total.asLogValue("total"),
)

log.info("order placed", order)
```

</td></tr>
</table>

```json log4cats
{"message":"order placed","logger_name":"orders","level":"INFO","order_id":"7","customer":"ann","total":"1999"}
{"message":"order placed","logger_name":"orders","level":"INFO","order":"Order(7,ann,1999)"}
```

```json logging4s
{"message":"order placed: order_id -> (7), customer -> (ann), total -> (1999)","logger_name":"orders","level":"INFO","order_id":7,"customer":"ann","total":1999,"source":"Orders.scala:42"}
{"message":"order placed: order -> (id -> (7), customer -> (ann), total -> (1999))","logger_name":"orders","level":"INFO","order":{"id":7,"customer":"ann","total":1999},"source":"Orders.scala:42"}
```

### An error

The message comes first and the exception second, the other way round from `log4cats`:

<table>
<tr><th width="50%">log4cats</th><th width="50%">logging4s</th></tr>
<tr><td valign="top">

```scala log4cats
log.error(
  Map("order_id" -> order.id.toString),
  error,
)("payment failed")
```

</td><td valign="top">

```scala logging4s
log.error(
  "payment failed",
  error,
  order.id.asLogValue("order_id"),
)
```

</td></tr>
</table>

```json log4cats
{"message":"payment failed","logger_name":"orders","level":"ERROR","order_id":"7"}
```

```json logging4s
{"message":"payment failed: class=java.lang.IllegalStateException, message=card declined, order_id -> (7)","logger_name":"orders","level":"ERROR","order_id":7,"source":"Orders.scala:42"}
```

Both write the same `stack_trace`.

### Context

Fields that belong to a logger work the same way in both. A request id in `log4cats` travels with the logger you pass
on. In `logging4s` it can belong to the effect, so the handler keeps the logger it already has:

<table>
<tr><th width="50%">log4cats</th><th width="50%">logging4s</th></tr>
<tr><td valign="top">

```scala log4cats
log.addContext(Map("component" -> "orders"))

val scoped = log.addContext(Map("request_id" -> id))

handle(scoped, order)
```

</td><td valign="top">

```scala logging4s
log.withContextValues("orders".asLogValue("component"))

local.scoped(id.asLogValue("request_id")) {
  handle(log, order)
}
```

</td></tr>
</table>

`log` here is wrapped once with `Logging.contextual`, and `local` is an `IOLocalContext`; see
[On an effect](context.md#on-an-effect). Passing `log.withContextValues(…)` on, as with `addContext`, works too.

[`ComingFromLog4catsSpec`](../benchmarks/src/test/scala/logging4s/benchmarks/ComingFromLog4catsSpec.scala) compiles both
programs and checks that this page shows the same code.
[`ComingFromLog4catsOutputSpec`](../benchmarks/src/test/scala/logging4s/benchmarks/ComingFromLog4catsOutputSpec.scala)
runs them, compares the records with the ones above, and checks the behavior described below.

## Before you start

Stay with `log4cats` if one of these is a requirement:

* **Scala 2, Scala.js or Scala Native.** `log4cats` publishes its core for all of them. `logging4s` is JVM only and needs
  Scala 3.9 and JDK 17, or newer.
* **Libraries that ask for a `LoggerFactory[F]` or a `Logger[F]`.** `log4cats` is the common logging interface of the
  Typelevel ecosystem, and `logging4s` has no adapter to it. Keep an `Slf4jFactory` for such a library, next to your own
  `logging4s` loggers. If most of your code is of this kind, a second API may not pay for itself.
* **Logs collected as values.** `WriterLogger` and `DeferredLogger` have no counterpart in `logging4s`.
* **Loggers for `EitherT`, `OptionT` and `Kleisli` found by the compiler.** `log4cats` derives them from a `Logger[F]`.
  Here you call [`mapK`](runtimes.md#another-effect-from-a-logger-you-have).

If your fields are few and are strings anyway, `log4cats` already does the job. Speed is no reason to move either: in
[our benchmarks](../BENCHMARKS.md) a written line is 5 to 10% cheaper with `log4cats`. Only a call below the level is
cheaper with `logging4s`.

## One class at a time

1. Add `logging4s-cats` and `logging4s-logback`, and leave `logback.xml` alone. `LogstashEncoder` writes the records of
   both libraries. So does [`Logging4sEncoder`](backends.md#logging4sencoder), but it has names of its own, such as
   `logger` in place of `logger_name`, so switch encoders in a separate step or not at all.
2. Decide what the output should look like. [The settings below](#keeping-the-old-records) keep it close to the old one.
3. Pick a class, replace its `Logger[F]` with a `Logging[F]`, and translate the calls. Use the same logger name and the
   levels in `logback.xml` apply to both.
4. While both are in use, set a request id in both. Neither library sees the context of the other:

   ```scala together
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
   ```

5. When the last class has moved, drop `log4cats-slf4j`, unless you still pass a `LoggerFactory` to a library.

## Dashboards, alerts and searches

These are the changes a saved search can notice, with `LogstashEncoder` on both sides:

| | `log4cats` | `logging4s` by default | To keep the old one |
| --- | --- | --- | --- |
| `message` | your text | your text, then the values | `includeValuesInMessage = false` |
| `message` with an exception | your text | your text, then the class and message of the exception | no setting, search by prefix |
| The key `orderId` | `orderId` | `order_id` | `KeyNameStyle.AsIs` |
| A number or a boolean | a string, `"7"` | `7` | `order.id.toString.asLogValue("order_id")` |
| A case class | a string you made | an object | log its fields one by one |
| `None` | a string you made | `null` | `omitAbsentValues = true` leaves it out |
| The call site | not written | `source` | `includeSourcePosition = false` |
| A field called `thread`, `logger` or `timestamp` | as you named it | `thread_2` | another name |

A field of your own called `source` keeps its name, and the call site becomes `source_2`.

### Keeping the old records

With these settings, a record whose values are strings is the same in both libraries, field by field:

```scala kept
given LoggableEncodingConfig =
  LoggableEncodingConfig(
    keyNameStyle = KeyNameStyle.AsIs,
    includeValuesInMessage = false,
    includeSourcePosition = false,
  )
```

The `given` has to be in scope where the loggers are created and where models derive `Loggable`; see
[Where the configuration is read](configuration.md#where-the-configuration-is-read).

An exception is still described in the message, so an alert on `message` equal to `payment failed` stops firing. Before
you move the code, change it to a prefix, or to the level and the logger name.

### Fields that change their type

An index remembers the type of a field. This is what OpenSearch 3.10 does with the default dynamic mapping:

| The index has | The new record has | Result |
| --- | --- | --- |
| a string, `"7"` | a number, `7` | accepted, and still searched as text |
| a number | a string that reads as a number | accepted |
| a string | an object | **the record is rejected** |
| an object | a string | **the record is rejected** |

* Give an object a key that the old records do not use for a string. If `log4cats` wrote `"order" -> order.toString`,
  log `order.asLogValue("order_details")`, at least until no service writes the old field.
* With an index per day the last row matters too: the first record after midnight decides, and it can come from either
  library.
* A field that was a string can be summed or compared as a number only in an index created after the move.

## The MDC

`log4cats` passes its context through the MDC: it puts the map there for the time of the call and restores what was
there before. `logging4s` attaches the values to the record itself and does not touch the MDC. With a JSON encoder both
end up as fields. The difference shows elsewhere:

* **`%X{request_id}` in a pattern is empty** for a `logging4s` record. The same goes for anything else that reads the
  MDC, such as an MDC filter or a `SiftingAppender`. In a text layout the values are in the message, and
  `%marker` prints them as `key=json`. If something has to read a key from the MDC, keep that logger on `log4cats`.
* **What other code put into the MDC now appears.** `log4cats` clears the MDC for its call, so a `tenant` set by a Java
  filter or an agent is missing from its records. `logging4s` records carry it whenever it is set on the thread that
  writes. A fiber moves between threads, so do not use this for your own context.
* **One key can be written twice.** If `request_id` is in the MDC and is also a value, `LogstashEncoder` writes both.
  `Logging4sEncoder` writes the value only. With `LogstashEncoder`, use `excludeMdcKeyName`.

## The calls

`asLogValue` and the interpolator come from `import logging4s.core.syntax.all.*`.

| `log4cats` | `logging4s` |
| --- | --- |
| `Slf4jFactory.create[IO]` | the two `given` imports |
| `LoggerFactory[F].fromName("orders")`, `Slf4jLogger.fromName[F]("orders")` | `Logging.create[F]("orders")` |
| `LoggerFactory[F].getLogger`, `Slf4jLogger.getLogger[F]` | `Logging.create[F, OrderService]`, which returns an `F` |
| `def run[F[_]: Logger]` | `def run[F[*]: Logging]` |
| `log.info("started")` | the same |
| `log.info(Map("k" -> v.toString))("text")` | `log.info("text", v.asLogValue("k"))` |
| `log.error(error)("text")` | `log.error("text", error)` |
| `log.error(Map("k" -> v.toString), error)("text")` | `log.error("text", error, v.asLogValue("k"))` |
| `log.addContext(Map("k" -> v.toString))` | `log.withContextValues(v.asLogValue("k"))` |
| `log.isDebugEnabled`, an `F[Boolean]` | `log.enabled(Level.Debug)`, a `Boolean` |
| `log.mapK(fk)` | `log.mapK([A] => (fa: F[A]) => fk(fa))` |
| `NoOpLogger[F]` | `Logging.noop[F]` |
| `Slf4jLogger.getLoggerFromBlockingSlf4j` | a `Delay` that uses `blocking`, see [A sink that can block](runtimes.md#a-sink-that-can-block) |
| `log.withModifiedString(f)` | none |
| `LoggerFactory[F].addContext(…)` | none; `Logging.create[F](name, context)` for each logger |

When one key is set twice, the call wins over the context, and the later context over the earlier, as in `log4cats`.

## What behaves differently

* **`info"…"` compiles in both and writes something else.** In `log4cats` the values stay in the text. In `logging4s`
  they leave it and become fields: `info"order ${order.id} placed"` goes from the message `order 7 placed` to
  `order placed: order_id -> (7)`. An exception in a hole becomes the cause, with its stack trace. Check these calls one
  by one.
* **`log.info(s"order $id placed")` does not compile.** The message has to be [static](logging.md#the-message-is-static).
  Move the values out of it.
* **The level is read when the effect is built**, and once more when it runs. In `log4cats` it is read only when the
  effect runs, so an effect built while `debug` was off starts to log after you switch it on. A `logging4s` one stays
  silent.
* **The arguments of a call below the level are not evaluated.** In `log4cats` the message is not, but the map is built
  either way. A guard with `isDebugEnabled` around a costly map can go.
* **A nested class has another name.** `getLogger` calls it `Orders.Repository`, and
  `Logging.create[F, Orders.Repository]` calls it `Orders$Repository`. A level set for the name with a dot no longer
  applies. Pass the name as a string to keep it.
* **Values are rendered late.** A `Map[String, String]` is fixed at the call. A mutable value given to `logging4s` can
  change before an asynchronous appender writes it; see
  [When values are rendered](logging.md#when-values-are-rendered).

## Tests

`log4cats-testing` and `RecordingLogging`, which is part of `logging4s-core`, are used the same way:

<table>
<tr><th width="50%">log4cats</th><th width="50%">logging4s</th></tr>
<tr><td valign="top">

```scala log4cats
val log = StructuredTestingLogger.impl[IO]()

for
  _      <- placed(log, order)
  logged <- log.logged
yield
  logged.head.message shouldBe "order placed"
  logged.head.ctx("order_id") shouldBe "7"
```

</td><td valign="top">

```scala logging4s
val log = RecordingLogging[IO]()

placed(log, order).map { _ =>
  log.recorded.head.message shouldBe "order placed"
  log.recorded.head.jsonOf("order_id") shouldBe Some("7")
}
```

</td></tr>
</table>

* `recorded` is a plain `Vector`, not an effect. Read it after the program has run, as in the `map` above.
* `message` is your text without the values, whatever the configuration.
* `jsonOf` returns JSON, so a string comes with its quotes: `Some("\"ann\"")`. `plainOf("customer")` gives `Some("ann")`.
* `INFO(message, throwOpt, ctx)` becomes a `RecordedEvent` with `level`, `message`, `cause` and `fields`.
* `TestingLoggerFactory` has no counterpart. `RecordingLogging` is one logger and does not record a name, so pass the
  `Logging[F]` into the code under test.

More in [Testing](testing.md).
