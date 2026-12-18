# Backends

[← back to the README](../README.md) · [all guides](README.md)

A backend takes the rendered values to your logging framework. You choose one with a module and an import; the log calls
stay the same:

```scala
import logging4s.logback.LogbackInstances.given // or Log4j2Instances, Slf4jInstances, ConsoleInstances

val log = Logging.createUnsafe("Main")

log.info("user created", User(1, "John"))
```

| Backend | How a value arrives | Nested JSON |
| --- | --- | --- |
| [`logback`](#logback) | one marker per record, which an encoder writes as raw JSON | yes |
| [`log4j2`](#log4j2) | a `MapMessage`, which a JSON template writes as raw JSON | yes, with `JsonTemplateLayout` |
| [the console](#the-console) | the backend writes the whole line itself | yes |
| [`slf4j`](#slf4j) | `addKeyValue` of slf4j 2.x | up to the provider; usually a string |

Nested JSON means that `user` is an object a search can look into, and not text:

```jsonc
// logback, log4j2, console
{"message":"user created: user -> (id -> (1), name -> (John))","user":{"id":1,"name":"John"}}

// slf4j with a provider that writes values as strings
{"message":"user created: user -> (id -> (1), name -> (John))","user":"{\"id\":1,\"name\":\"John\"}"}
```

`logging4s` never touches your `logback.xml` or `log4j2.xml`. It attaches the values, and your encoder or layout decides
what to write. A plain text layout prints the message and ignores the rest.

* [logback](#logback)
* [log4j2](#log4j2)
* [slf4j](#slf4j)
* [The console](#the-console)
* [A backend of your own](#a-backend-of-your-own)

## logback

Two encoders write the values as nested JSON. `Logging4sEncoder` comes with the module. `LogstashEncoder` is from
`logstash-logback-encoder`, which the module depends on.

| | `Logging4sEncoder` | `LogstashEncoder` |
| --- | --- | --- |
| Speed | [measured side by side](../BENCHMARKS.md#backends) | |
| Options | the ones below | very many |
| Third-party logstash markers | ignored | written |

<!-- after the run: put back in the Speed row how the two encoders compare, from BENCHMARKS.md -->

If a dependency of yours attaches logstash markers, stay on `LogstashEncoder`.

### Logging4sEncoder

```xml
<encoder class="logging4s.logback.Logging4sEncoder">
  <timestampField>time</timestampField>
  <messageField>msg</messageField>
  <includeThread>false</includeThread>
</encoder>
```

It writes `@timestamp`, `level`, `logger`, `thread` and `message`, then the MDC, the key-value pairs of slf4j 2.x,
`stack_trace` if there is a cause, and your values. So `logger.atInfo().addKeyValue("request_id", id).log("event")` from
a library keeps its field.

| Option | Default |
| --- | --- |
| `timestampField`, `levelField`, `loggerField`, `threadField`, `messageField`, `stackTraceField` | `@timestamp`, `level`, `logger`, `thread`, `message`, `stack_trace` |
| `includeThread`, `includeMdc`, `includeKeyValuePairs` | `true` |

A line never carries a key twice:

* an MDC entry or a key-value pair with the key of one of your values is dropped, since the value is more specific;
* anything named like one of the encoder's own fields gets the first free suffix, `level_2`, also when you rename them;
* two of these fields given one name are told apart the same way, with a warning in logback's status.

An MDC entry or a pair without a value is `null`. Any other pair is written as its `toString` in quotes, or as
`[failed to render: …]` if that throws.

### LogstashEncoder

```xml
<encoder class="net.logstash.logback.encoder.LogstashEncoder"/>
```

It needs no setup to show the values. It writes the MDC on its own, so an MDC entry and a value with the same key both
reach the line; leave the entry out with `excludeMdcKeyName`.

### Other appenders

The JSON is rendered only when an encoder asks for it, and once however many ask, so an appender that prints text alone
does not pay for it. `%marker` in a pattern prints the values as `key=json`.

## log4j2

Add `log4j-layout-template-json` and use a template that asks for the message twice:

```json
{
  "message": {"$resolver": "message", "stringified": true},
  "data": {"$resolver": "message"}
}
```

The first line is the text for people, the second is the object with your values. A template with
`{"$resolver": "message"}` alone writes the values and **loses the text**: that is how the resolver treats a
`MapMessage`. This template is checked by a test against a real `JsonTemplateLayout`.

The values do not go through the thread context (MDC).

## slf4j

For a provider other than logback or log4j2. The module depends on `slf4j-api` 2.x only and hands each value to
`addKeyValue` as a string of JSON, because an slf4j key-value pair has no notion of raw JSON. What the line looks like is
up to the provider.

## The console

Structured JSON straight to stdout, with no logging framework and no XML. It fits containers:

```scala
import logging4s.console.ConsoleInstances.given

Logging.create[IO]("Main").flatMap(_.info("user created", User(1, "John")))
```

Settings are HOCON under `logging4s.console`. Put yours in `application.conf`:

```hocon
logging4s.console {
  level  = "info"    # off | error | warn | info | debug | trace
  format = "json"    # json | plain
  color  = "auto"    # auto | on | off, for the plain format
  stream = "stdout"  # stdout | stderr
  max-stack-trace-lines = -1   # -1 keeps the whole trace

  levels {
    "io.netty"       = "warn"
    "io.grpc"        = "off"
    com.acme.Service = "debug"
  }
}
```

The values above, `levels` aside, are the defaults. All but `levels` can also be set with an environment variable:
`LOGGING4S_CONSOLE_LEVEL`, `_FORMAT`, `_COLOR`, `_STREAM` and `_MAX_STACK_TRACE_LINES`.

* **Levels.** A name in `levels` matches a logger of that name and everything below it, so `io.netty` covers
  `io.netty.channel`. The longest match wins. `off` silences a logger.
* **A wrong value is an error.** With `level = "warning"`, creating the first logger throws an
  `IllegalArgumentException` that names it.
* **There is no reload.** The default configuration is read once per process, and a logger takes its level when it is
  created. To change levels while running, create loggers under a new `given ConsoleConfig`.
* **Colors.** `auto` uses them only when the process runs in a terminal, so piped and container logs stay clean. The
  question is about the process and not the stream: with `stream = "stderr"` sent to a file while stdout stays on a
  terminal, set `color = "off"`.

## A backend of your own

A backend is a `Logging[F]` and a `given LoggingFactory` that creates it. This one writes JSON lines with `println`:

```scala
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
```

* The four methods above are all there is to implement. The methods for each level are `final` and call `emit`.
* `LogRecord.prepare` merges the context, applies the key style, makes keys unique and adds `source`. `LogMessage.render`
  writes the text. Use both, and your backend follows the same rules as the others.
* `emitWith(context, …)` logs one record with extra context, and `Logging.contextual` calls it. By default it creates a
  logger for each record. Override it to merge the context into the record, as every backend here does.
* `StructuredJson.Builder` writes a JSON line into one buffer, for when the speed matters.

A backend meant for this repository also has a conformance suite to pass; see
[CONTRIBUTING.md](../CONTRIBUTING.md#backend-conformance).
