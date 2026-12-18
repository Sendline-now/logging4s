# Benchmarks

[← back to the README](README.md)

What one log line costs with `logging4s` next to plain SLF4J, scribe, log4cats and zio-logging, which backend and JSON
library to choose, and what each runtime adds. Every number here is the time or the memory of **one log call, so lower
is better**.

<!-- after the run: put the numbers of the chart into the alt text, as mongo4s does -->
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="benchmarks/charts/loggers-dark.svg">
  <img src="benchmarks/charts/loggers-light.svg" width="520" alt="Time and memory of one JSON log line with five fields, for plain SLF4J, logging4s, scribe, log4cats and zio-logging">
</picture>

<!-- after the run: three or four bold bullets with the numbers that matter, for example:
* the time of an info line with five fields with logging4s, next to plain SLF4J, scribe, log4cats and zio-logging;
* how logging4s on cats-effect compares with log4cats, and on ZIO with zio-logging, in time and in memory;
* what a debug call below the level costs, and whether any logger builds its arguments there;
* where logging4s loses, and by how much (most likely to plain SLF4J, because it writes the values twice by default).
-->

On this page:

* [logging4s and the other loggers](#logging4s-and-the-other-loggers)
* [Backends](#backends)
* [JSON libraries](#json-libraries)
* [Choosing a runtime](#choosing-a-runtime)
* [Getting the most out of logging4s](#getting-the-most-out-of-logging4s)
* [How it was measured](#how-it-was-measured)

## logging4s and the other loggers

Every logger writes the same JSON line about the same order, into a sink that discards the bytes. There is no disk and no
console, so what is measured is the logging library's own work: checking the level, collecting the values, building the
JSON and handing the bytes to the appender.

Four operations, each one a call that a service makes all the time:

| Operation | What the call does | Why it matters |
| --- | --- | --- |
| A debug call below the level | `debug` with five fields, on a logger set to `INFO` | most debug calls in production are off, and each one is still paid for |
| An info line with five fields | `info("order placed")` with the order id, customer id, total, currency and item count | the line a service writes most |
| An error line with a stack trace | `error("payment failed")` with an exception and the same five fields | the stack trace is usually the largest part of a line |
| An info line inside a request | the same info line, with a request id set in the context first | how every line of a request gets its id |

The libraries and how each one is called:

| Logger | Writes JSON with | The info line |
| --- | --- | --- |
| Plain SLF4J | logback and `LogstashEncoder` | `log.atInfo().addKeyValue("order_id", id)…log("order placed")` |
| **logging4s** | logback and `LogstashEncoder` | `log.info("order placed", order.id.asLogValue("order_id"), …)` |
| scribe | `ScribeCirceJsonSupport`, from scribe-json-circe | `log.info("order placed", data("order_id", order.id), …)` |
| log4cats | logback and `LogstashEncoder`, through log4cats-slf4j | `log.info(Map("order_id" -> order.id.toString, …))("order placed")` |
| zio-logging | its `consoleJsonLogger`, with the annotations added to the default format | `ZIO.logInfo("order placed") @@ ZIOAspect.annotated("order_id" -> …)` |

The request id is set the way each library suggests: `MDC.put` and `MDC.remove` around the call for SLF4J, `MDC { … }`
for scribe, `StructuredLogger.withContext` for log4cats, `ZIO.logAnnotate` for zio-logging, and for `logging4s`
`Logging.contextual` with a scoped context on cats-effect, ZIO and Kyo, or `withContextValues` without an effect and on
rapid.

Plain SLF4J is the floor: one call into logback with no Scala library on top. The difference between its column and
another one is what that library adds.

### Without an effect

Time:

<!-- report:loggers-direct-time -->

*The table appears after the run.*

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-direct-memory -->

*The table appears after the run.*

<!-- /report -->

### On cats-effect

Time:

<!-- report:loggers-cats-time -->

*The table appears after the run.*

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-cats-memory -->

*The table appears after the run.*

<!-- /report -->

### On ZIO

Time:

<!-- report:loggers-zio-time -->

*The table appears after the run.*

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-zio-memory -->

*The table appears after the run.*

<!-- /report -->

### What to take from it

<!-- after the run: three to five bullets on what the tables show. Say plainly where logging4s is slower or allocates
more than another logger, and why. Cover the debug row (which loggers build their arguments before the level check),
the request row (what setting a request id costs in each library), and the gap between logging4s and plain SLF4J. -->

The lines are not the same size, and that is part of the cost:

* **`logging4s` writes more by default.** It puts the values in the message text as well, `order placed: order_id ->
  (1048576), …`, and adds the file and line of the call as `source`. Its info line is about 150 bytes longer than the
  one of plain SLF4J. [Leaving the values out of the message](#leave-the-values-out-of-the-message) takes most of that
  back.
* **log4cats, scribe and zio-logging write every value as a string**, `"order_id":"1048576"`, because their APIs take
  strings or call `toString`. `logging4s` and SLF4J write a number as a number.
* **scribe and zio-logging write their own JSON**, so their lines have other fields. scribe adds the class, method, file,
  line and date, and writes the values as a list of pairs. zio-logging writes the time, level, fiber and message, and its
  line is the shortest here.
* **scribe's handler formats a text line before its JSON writer runs**, and throws it away. It is given a formatter of
  the message alone, so it does not pay for a text line nobody reads.

## Backends

The same five fields, and the whole order as one nested value, through each `logging4s` backend. There is no effect
here, and each line goes into the same kind of sink as above.

<!-- report:backends -->

*The table appears after the run.*

<!-- /report -->

* **logback with `LogstashEncoder`** is the common setup, and the one in the comparison above.
* **logback with `Logging4sEncoder`** uses the encoder that comes with `logging4s`. It builds the line in one pass,
  without Jackson. See [Backends](docs/backends.md#logback) for when to choose it.
* **log4j2 with `JsonTemplateLayout`** uses the template from [Backends](docs/backends.md#log4j2), with the message as
  text and the values as an object, through log4j2's own `OutputStreamAppender`.
* **console** is the standalone backend, writing JSON to standard output.
* **slf4j** hands each value to `addKeyValue` as a string of JSON, here with logback and `LogstashEncoder` behind it. A
  nested value arrives as a string and not as an object.

The order is twelve fields with an address and three items, about 530 bytes of JSON.

<!-- after the run: one or two sentences on which backend is fastest and which allocates least, and how much
Logging4sEncoder saves over LogstashEncoder, if anything. -->

## JSON libraries

A value logged with `derives Loggable` needs no JSON library. A type that already has a codec can log through it with
`Loggable.fromEncoders`. This is what rendering the order costs with each one.

<!-- after the run: put the numbers of the chart into the alt text -->
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="benchmarks/charts/codecs-dark.svg">
  <img src="benchmarks/charts/codecs-light.svg" width="520" alt="Time to render one order as JSON with derives Loggable and eleven JSON libraries">
</picture>

<!-- report:codecs -->

*The table appears after the run.*

<!-- /report -->

* **JSON** is the field of the line. It is rendered once per line, whatever the backend.
* **Message text** is the text of the value in the message. A derived `Loggable` writes it directly. With
  `fromEncoders` it is read back from the library's JSON, so it costs a JSON rendering on top. With
  [`includeValuesInMessage = false`](#leave-the-values-out-of-the-message) it is not rendered at all.
* Some libraries write the fields in another order: spray-json sorts them, and argonaut follows a hash.

<!-- after the run: say where derives Loggable stands among the libraries, and which library to prefer for a type that
already has a codec. -->

## Choosing a runtime

The API is the same on all four, and so is the backend: logback and `LogstashEncoder`. The same operations as above:

Time:

<!-- report:runtimes-time -->

*The table appears after the run.*

<!-- /report -->

Memory allocated in the JVM:

<!-- report:runtimes-memory -->

*The table appears after the run.*

<!-- /report -->

<!-- after the run: bullets on what each runtime adds over the column without an effect, which one is cheapest, and
what the request row costs on each. -->

* If your application already uses a runtime, stay with it.
* rapid has no fiber-local context, so its request row makes a new logger with `withContextValues`, as the column
  without an effect does.
* These are calls one at a time. They say nothing about how a runtime schedules thousands of fibers.

## Getting the most out of logging4s

### Leave the values out of the message

By default each value is written twice: as a JSON field, and as text in the message for people who read the line. A
pipeline that reads only the JSON can turn the text off with `includeValuesInMessage = false` in the
[configuration](docs/configuration.md#the-message). The same backend, logback and `LogstashEncoder`:

<!-- report:message -->

*The table appears after the run.*

<!-- /report -->

<!-- after the run: say how much time and memory the setting saves on each operation. -->

### Do not guard a debug call

A call below the logger's level checks the level first and evaluates none of its arguments, so
`if log.isDebugEnabled` adds nothing. The first row of [the tables above](#logging4s-and-the-other-loggers) is that
call.

<!-- after the run: state what the debug row costs for logging4s, next to the other loggers. -->

### Asynchronous appenders

These benchmarks write on the calling thread. logback's and log4j2's asynchronous appenders move the encoding to another
thread, and `logging4s` works with them unchanged; see [Design](DESIGN.md#writes-are-synchronous). They are not measured
here: with a sink that discards the bytes, a queue only adds a handoff, and the number would say more about the queue
than about the logger.

## How it was measured

<!-- after the run: the dates of the run -->
Measured with [JMH](https://github.com/openjdk/jmh). The code is in [benchmarks](benchmarks/src/main/scala/logging4s/benchmarks):
[LoggerBenchmark](benchmarks/src/main/scala/logging4s/benchmarks/LoggerBenchmark.scala) for the loggers and the
runtimes, [BackendBenchmark](benchmarks/src/main/scala/logging4s/benchmarks/BackendBenchmark.scala) for the backends and
the message text, and [CodecBenchmark](benchmarks/src/main/scala/logging4s/benchmarks/CodecBenchmark.scala) for the
JSON libraries.

* One thread. Each number is the mean of 3 JVMs with 5 iterations each, after a warmup.
* A measured operation of `LoggerBenchmark` is 1,000 log calls, and the numbers are divided by 1,000. On a runtime the
  1,000 calls are one effect, each call a step of it, so the cost of starting an effect is spread thin, as it is in a
  service that logs inside a request.
* Before it is measured, every logger writes each line once into a recording, and the benchmark stops if a field, the
  stack trace or the request id is missing, or if a debug call below the level writes anything. A test runs the same
  check: `sbt benchmarks/test`.
* The memory is what a call allocates in the JVM. The sink counts the bytes and keeps nothing.
* zio-logging and the console backend print to standard output, which points at the sink for the run.
* The values come from an order held in a field, so the JIT cannot fold them into constants.
* The exception of the error line is created once, before the run, and has the same stack for every logger.

<!-- after the run: JMH's 99.9% error as a share of the score, for each suite, and which numbers are worse -->

| | |
| --- | --- |
| Machine | <!-- after the run: CPU, memory and OS, from engine.txt --> |
| JVM | <!-- after the run: from java.txt -->, G1, a 1 GB heap |
| Loggers | SLF4J 2.0.20, logback 1.6.8, logstash-logback-encoder 9.0, log4j2 2.26.1, scribe 3.19.1, log4cats 2.8.0, zio-logging 2.5.5 |
| Runtimes | cats-effect 3.7.1, ZIO 2.1.28, Kyo 1.0.0-RC7, rapid 2.10.0 |
| JSON libraries | jsoniter-scala 2.45.0, circe 0.14.17, zio-json 1.1.3, play-json 3.0.6, upickle 4.4.3, borer 1.19.0, weepickle 1.9.1, spray-json 1.3.6, argonaut 6.3.10, fabric 1.30.7, json4s 4.0.7 |

### Reproducing the run

It needs Linux, JDK 25, sbt, Docker and Python 3. The [runner](benchmarks/run-linux.sh) runs the JVM in a container with
no network, on its own CPUs. There is no server to start.

```bash
SMOKE=1 bash benchmarks/run-linux.sh                                   # a few minutes: checks the setup
bash benchmarks/run-linux.sh                                           # everything, about an hour
SUITES="Backend Codec" bash benchmarks/run-linux.sh                    # only these suites
python3 benchmarks/report.py target/jmh-<date>                         # the tables
python3 benchmarks/report.py target/jmh-<date> --write BENCHMARKS.md   # the tables and charts of this page
```

By default the JVM takes CPUs 0–15. On a smaller machine set `JVM_CPUS` to the CPUs it may use.
