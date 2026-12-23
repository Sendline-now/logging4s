# Benchmarks

[← back to the README](README.md)

What one log line costs with `logging4s` next to plain SLF4J, scribe, log4cats and zio-logging, which backend and JSON
library to choose, and what each runtime adds. Every number here is the time or the memory of **one log call, so lower
is better**.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="benchmarks/charts/loggers-dark.svg">
  <img src="benchmarks/charts/loggers-light.svg" width="520" alt="Time and memory of one JSON log line with five fields. Plain SLF4J and logback: 0.66 µs, 1.14 KB. logging4s: 0.98 µs, 2.43 KB. scribe: 1.90 µs, 9.43 KB. logging4s on cats-effect: 1.08 µs, 2.50 KB. log4cats: 1.03 µs, 2.49 KB. logging4s on ZIO: 1.08 µs, 2.74 KB. zio-logging: 3.43 µs, 13.8 KB">
</picture>

* **An info line with five fields:** about 1 µs and 2.4 to 2.7 KB with `logging4s` on any runtime, 1.9 µs and 9.4 KB with
  scribe, and 3.4 µs and 13.8 KB with zio-logging.
* **On ZIO, `logging4s` is three times as fast as zio-logging** and allocates a fifth to a third of its memory, on every
  operation. On cats-effect, log4cats is 5 to 10% faster than `logging4s`, with the same memory.
* **A debug call below the level costs `logging4s` 1 to 34 ns** and at most 65 bytes. log4cats takes 302 ns and
  zio-logging 682 ns, because both build their fields before the level is checked.
* **Plain SLF4J is the floor:** 0.66 µs and 1.1 KB. `logging4s` takes about 50% more by default, because it writes every
  value twice. With the values only as fields it takes [0.71 µs and 1.6 KB](#leave-the-values-out-of-the-message).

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

| Operation | Plain SLF4J | **logging4s** | scribe |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0.56 ns | 1.09 ns | 2.64 ns |
| An info line with five fields | 0.66 µs | 0.98 µs | 1.90 µs |
| An error line with a stack trace | 2.68 µs | 3.26 µs | 7.62 µs |
| An info line inside a request | 0.78 µs | 1.21 µs | 2.74 µs |

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-direct-memory -->

| Operation | Plain SLF4J | **logging4s** | scribe |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0 B | 0 B | 0 B |
| An info line with five fields | 1.14 KB | 2.43 KB | 9.43 KB |
| An error line with a stack trace | 15.7 KB | 17.3 KB | 42.4 KB |
| An info line inside a request | 1.43 KB | 2.86 KB | 12.0 KB |

<!-- /report -->

### On cats-effect

Time:

<!-- report:loggers-cats-time -->

| Operation | Plain SLF4J | **logging4s** | log4cats |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0.56 ns | 33.7 ns | 302 ns |
| An info line with five fields | 0.66 µs | 1.08 µs | 1.03 µs |
| An error line with a stack trace | 2.68 µs | 3.21 µs | 3.03 µs |
| An info line inside a request | 0.78 µs | 1.53 µs | 1.39 µs |

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-cats-memory -->

| Operation | Plain SLF4J | **logging4s** | log4cats |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0.00 KB | 0.07 KB | 1.51 KB |
| An info line with five fields | 1.14 KB | 2.50 KB | 2.49 KB |
| An error line with a stack trace | 15.7 KB | 17.2 KB | 17.1 KB |
| An info line inside a request | 1.43 KB | 3.83 KB | 3.83 KB |

<!-- /report -->

### On ZIO

Time:

<!-- report:loggers-zio-time -->

| Operation | Plain SLF4J | **logging4s** | zio-logging |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0.56 ns | 5.99 ns | 682 ns |
| An info line with five fields | 0.66 µs | 1.08 µs | 3.43 µs |
| An error line with a stack trace | 2.68 µs | 3.16 µs | 9.18 µs |
| An info line inside a request | 0.78 µs | 1.38 µs | 4.31 µs |

<!-- /report -->

Memory allocated in the JVM:

<!-- report:loggers-zio-memory -->

| Operation | Plain SLF4J | **logging4s** | zio-logging |
| --- | ---: | ---: | ---: |
| A debug call below the level | 0.00 KB | 0.06 KB | 3.39 KB |
| An info line with five fields | 1.14 KB | 2.74 KB | 13.8 KB |
| An error line with a stack trace | 15.7 KB | 17.4 KB | 54.0 KB |
| An info line inside a request | 1.43 KB | 3.78 KB | 15.8 KB |

<!-- /report -->

### What to take from it

* **`logging4s` is slower than plain SLF4J on every line, by 0.3 to 0.6 µs**, and allocates 1.3 to 1.6 KB more. Most of it
  is the text of the values in the message: without it, an info line takes 0.71 µs against SLF4J's 0.66 µs.
* **log4cats is a little faster than `logging4s` on cats-effect:** 1.03 against 1.08 µs for an info line, 3.03 against
  3.21 µs with a stack trace, and 1.39 against 1.53 µs in a request, with the same memory. Its line is shorter: the values
  are strings and are not repeated in the message.
* **scribe takes about twice the time of `logging4s`, and zio-logging three times**, with two and a half to five times
  the memory, on every line. Both build their own JSON.
* **A debug call below the level** costs nothing measurable without an effect: 0.6 ns with SLF4J, 1.1 ns with
  `logging4s` and 2.6 ns with scribe. log4cats builds the `Map` of fields and zio-logging applies the annotations before
  the level is checked, so a call that writes nothing still takes 302 and 682 ns and allocates 1.5 and 3.4 KB.
  `logging4s` evaluates none of its arguments there.
* **A request id** adds 0.12 µs with SLF4J's `MDC`, 0.2 to 0.45 µs with `logging4s` depending on the runtime, 0.36 µs
  with log4cats's `withContext`, and 0.9 µs with zio-logging's `logAnnotate`.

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

| Backend | Five fields: time | Five fields: memory | An order: time | An order: memory |
| --- | ---: | ---: | ---: | ---: |
| logback, `LogstashEncoder` | 0.98 µs | 2.43 KB | 2.53 µs | 10.5 KB |
| logback, `Logging4sEncoder` | 0.96 µs | 3.64 KB | 2.30 µs | 11.3 KB |
| log4j2, `JsonTemplateLayout` | 1.69 µs | 2.56 KB | 4.07 µs | 8.10 KB |
| console | 0.88 µs | 2.86 KB | 2.16 µs | 9.77 KB |
| slf4j, with logback behind it | 1.18 µs | 2.89 KB | 2.93 µs | 10.7 KB |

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

The console backend is the fastest, 0.88 µs for five fields and 2.16 µs for the order. `Logging4sEncoder` is level with
`LogstashEncoder` on five fields and 9% faster on the order, and allocates about 1 KB more. log4j2 is the slowest, 1.69
and 4.07 µs, and allocates the least for the order, 8.1 KB.

## JSON libraries

A value logged with `derives Loggable` needs no JSON library. A type that already has a codec can log through it with
`Loggable.fromEncoders`. This is what rendering the order costs with each one.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="benchmarks/charts/codecs-dark.svg">
  <img src="benchmarks/charts/codecs-light.svg" width="520" alt="Time to render one order as JSON. jsoniter-scala: 0.19 µs. zio-json: 0.37 µs. derives Loggable: 0.45 µs. borer: 0.77 µs. upickle: 0.80 µs. weepickle: 0.82 µs. spray-json: 1.63 µs. circe: 1.72 µs. fabric: 2.65 µs. play-json: 2.73 µs. argonaut: 2.78 µs. json4s: 9.33 µs">
</picture>

<!-- report:codecs -->

| Codec | JSON: time | JSON: memory | Message text: time | Message text: memory |
| --- | ---: | ---: | ---: | ---: |
| jsoniter-scala | 0.19 µs | 0.57 KB | 1.26 µs | 4.50 KB |
| zio-json | 0.37 µs | 0.69 KB | 1.48 µs | 4.62 KB |
| **`derives Loggable`** | 0.45 µs | 1.34 KB | 0.48 µs | 2.05 KB |
| borer | 0.77 µs | 1.31 KB | 1.93 µs | 5.24 KB |
| upickle | 0.80 µs | 5.75 KB | 2.02 µs | 9.68 KB |
| weepickle | 0.82 µs | 2.04 KB | 2.07 µs | 6.13 KB |
| spray-json | 1.63 µs | 10.0 KB | 2.76 µs | 14.1 KB |
| circe | 1.72 µs | 6.74 KB | 2.97 µs | 10.5 KB |
| fabric | 2.65 µs | 11.7 KB | 3.87 µs | 15.6 KB |
| play-json | 2.73 µs | 19.2 KB | 4.34 µs | 23.4 KB |
| argonaut | 2.78 µs | 10.9 KB | 3.90 µs | 14.9 KB |
| json4s | 9.33 µs | 23.6 KB | 10.9 µs | 27.7 KB |

<!-- /report -->

* **JSON** is the field of the line. It is rendered once per line, whatever the backend.
* **Message text** is the text of the value in the message. A derived `Loggable` writes it directly. With
  `fromEncoders` it is read back from the library's JSON, so it costs a JSON rendering on top. With
  [`includeValuesInMessage = false`](#leave-the-values-out-of-the-message) it is not rendered at all.
* Some libraries write the fields in another order: spray-json sorts them, and argonaut follows a hash.

`derives Loggable` renders the JSON third, after jsoniter-scala and zio-json, and the message text more than twice as fast
as any library, because it does not go through JSON for it. With both parts it is the fastest: 0.93 µs, against
1.45 µs with jsoniter-scala and 4.7 µs with circe. For a type that already has a codec, jsoniter-scala and zio-json
cost the least; with the values left out of the message, only the JSON column counts, and jsoniter-scala is the fastest.

## Choosing a runtime

The API is the same on all four, and so is the backend: logback and `LogstashEncoder`. The same operations as above:

Time:

<!-- report:runtimes-time -->

| Operation | Plain SLF4J | No effect | cats-effect | ZIO | Kyo | rapid |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A debug call below the level | 0.56 ns | 1.09 ns | 33.7 ns | 5.99 ns | 5.21 ns | 5.22 ns |
| An info line with five fields | 0.66 µs | 0.98 µs | 1.08 µs | 1.08 µs | 1.05 µs | 0.99 µs |
| An error line with a stack trace | 2.68 µs | 3.26 µs | 3.21 µs | 3.16 µs | 3.26 µs | 3.29 µs |
| An info line inside a request | 0.78 µs | 1.21 µs | 1.53 µs | 1.38 µs | 1.34 µs | 1.22 µs |

<!-- /report -->

Memory allocated in the JVM:

<!-- report:runtimes-memory -->

| Operation | Plain SLF4J | No effect | cats-effect | ZIO | Kyo | rapid |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A debug call below the level | 0 B | 0 B | 65 B | 64 B | 0 B | 49 B |
| An info line with five fields | 1.14 KB | 2.43 KB | 2.50 KB | 2.74 KB | 2.55 KB | 2.54 KB |
| An error line with a stack trace | 15.7 KB | 17.3 KB | 17.2 KB | 17.4 KB | 17.3 KB | 17.3 KB |
| An info line inside a request | 1.43 KB | 2.86 KB | 3.83 KB | 3.78 KB | 3.18 KB | 2.99 KB |

<!-- /report -->

* **A line costs the same on every runtime:** 0.98 to 1.08 µs for an info line and 3.2 to 3.3 µs with a stack trace,
  within 0.1 µs of the column without an effect.
* **A request id costs the most on cats-effect,** 1.53 µs and 3.8 KB, against 1.22 µs on rapid, 1.34 µs on Kyo and
  1.38 µs on ZIO. A scoped context in an `IOLocal` or a `FiberRef` is a few more steps than a logger made with
  `withContextValues`.
* **A debug call below the level** takes 5 to 6 ns on ZIO, Kyo and rapid, and 34 ns on cats-effect. The cats-effect
  row includes handing the 1,000 calls to cats-effect's own thread pool, as `unsafeRunSync` does; the other runtimes run
  them on the calling thread.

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

| Configuration | Five fields: time | Five fields: memory | An order: time | An order: memory |
| --- | ---: | ---: | ---: | ---: |
| Values in the message and as fields, the default | 981 ns | 2.43 KB | 2.53 µs | 10.5 KB |
| Values only as fields | 708 ns | 1.61 KB | 1.28 µs | 2.88 KB |

<!-- /report -->

For five fields the setting saves 28% of the time and a third of the memory, and brings `logging4s` within 7% of plain
SLF4J. For the whole order it halves the time, 2.53 to 1.28 µs, and cuts the memory from 10.5 to 2.9 KB.

### Do not guard a debug call

A call below the logger's level checks the level first and evaluates none of its arguments, so
`if log.isDebugEnabled` adds nothing. The first row of [the tables above](#logging4s-and-the-other-loggers) is that
call.

It takes 1.1 ns without an effect, 5 to 34 ns on a runtime, and allocates nothing or a few bytes. log4cats and
zio-logging take 302 and 682 ns for the same call, so with them a guard does pay off.

### Asynchronous appenders

These benchmarks write on the calling thread. logback's and log4j2's asynchronous appenders move the encoding to another
thread, and `logging4s` works with them unchanged; see [Design](DESIGN.md#writes-are-synchronous). They are not measured
here: with a sink that discards the bytes, a queue only adds a handoff, and the number would say more about the queue
than about the logger.

## How it was measured

Measured with [JMH](https://github.com/openjdk/jmh) on December 18, 2026. The code is in [benchmarks](benchmarks/src/main/scala/logging4s/benchmarks):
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
* The memory is what a call allocates in the JVM, in decimal units: 1 KB is 1,000 bytes. The sink counts
  the bytes and keeps nothing.
* zio-logging and the console backend print to standard output, which points at the sink for the run.
* The values come from an order held in a field, so the JIT cannot fold them into constants.
* The exception of the error line is created once, before the run, and has the same stack for every logger.

JMH's 99.9% error is 3.4% of the score on the median for the loggers, 2.6% for the backends and 1.7% for the JSON
libraries. The worst is 7%, for spray-json's JSON and log4j2 on the order. Read smaller differences as none.

| | |
| --- | --- |
| Machine | Intel Core i7-13700KF, 64 GB, Windows 11 with WSL 2: Ubuntu 24.04, 16 CPUs for the JVM, Docker 29.10.2 |
| JVM | Temurin 25.0.5.1+2, G1, a 1 GB heap |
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
