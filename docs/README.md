# logging4s guides

[← back to the README](../README.md)

Each guide starts with a working example and then lists the details. Read [Getting started](getting-started.md)
first; the rest can be read in any order.

## Start here

| Guide | Read it when you want to |
| --- | --- |
| [Getting started](getting-started.md) | install the library, understand the quick start, or use another runtime, backend or JSON library |
| [Coming from log4cats](coming-from-log4cats.md) | move a service that uses `log4cats`, or run both libraries in it |

## Writing records

| Guide | Read it when you want to |
| --- | --- |
| [Logging](logging.md) | log values, choose their keys, use the interpolator, or print a large value on several lines |
| [Context](context.md) | put a request id or another value on every record |

## Describing values

| Guide | Read it when you want to |
| --- | --- |
| [Loggable](loggable.md) | make a type loggable, change its fields, or find the key a value logs under |
| [Secrets](secrets.md) | keep passwords, tokens and personal data out of the log |
| [Configuration](configuration.md) | change key names, the message style, or how absent values and sum types look |

## Output and runtime

| Guide | Read it when you want to |
| --- | --- |
| [Backends](backends.md) | set up `logback`, `log4j2`, `slf4j` or the console, or write a backend |
| [Runtimes](runtimes.md) | compare the runtimes, log without an effect type, or write to a sink that can block |
| [Testing](testing.md) | check in a unit test what was logged |

## Other documents

* [CHANGELOG.md](../CHANGELOG.md): what changed in each release.
* [COMPATIBILITY.md](../COMPATIBILITY.md): the compatibility policy and a migration guide for every major release.
* [DESIGN.md](../DESIGN.md): why the API has the shape it has, and the known limitations.
* [BENCHMARKS.md](../BENCHMARKS.md): logging4s next to plain SLF4J, scribe, log4cats and zio-logging, and what each
  backend, JSON library and runtime costs.
* [examples/](../examples/src/main/scala/logging4s/examples): runnable applications, and
  [`ReadmeSnippets.scala`](../examples/src/main/scala/logging4s/examples/ReadmeSnippets.scala), which compiles most of
  the code shown in these guides.
