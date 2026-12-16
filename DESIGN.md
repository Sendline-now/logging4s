# Design notes

[← back to the README](README.md)

Why `logging4s` is shaped the way it is. The README and the [guides](docs/README.md) say what the API does; this says
what was chosen, what it cost, and what is known not to be perfect.

* [Scala 3 only](#scala-3-only)
* [Everything around the core is a `given`](#everything-around-the-core-is-a-given)
* [The message is static text](#the-message-is-static-text)
* [Values render late, keys early](#values-render-late-keys-early)
* [Two ways to describe a type](#two-ways-to-describe-a-type)
* [A backend implements four methods](#a-backend-implements-four-methods)
* [How a value reaches each backend](#how-a-value-reaches-each-backend)
* [Writes are synchronous](#writes-are-synchronous)
* [`off` is a threshold, not a level](#off-is-a-threshold-not-a-level)
* [Old Jackson versions are not overridden](#old-jackson-versions-are-not-overridden)
* [A new organization is a major version](#a-new-organization-is-a-major-version)
* [Known limitations](#known-limitations)

## Scala 3 only

The API is based on `given`s, and derivation uses `Mirror` and `inline`, with no runtime reflection. The log methods are
`inline`, which is what lets a call check the level before it evaluates its arguments, and lets the compiler supply the
file and line.

## Everything around the core is a `given`

`logging4s-core` knows three small type classes: `LoggingFactory` for a backend, `Delay` for a runtime and `JsonEncoder`
for a JSON library. Every other module is an instance of one of them, so any combination works, and one of yours works as
well as one of ours. The core depends on no logging framework, no effect library and no JSON library.

## The message is static text

A message with values in it is different for every record, so nothing can group by it: not a search, not an alert, not a
count of errors by kind. The library keeps the two apart. The message is an aggregation key, and the values are fields,
rendered after the message for people. An `s"…"` with a hole is refused by the compiler, with a pointer to the
interpolator, which takes the values out of the text.

## Values render late, keys early

A `LoggableValue` holds the value and its `Loggable`, and renders on first read, so a record that is not written pays
for neither form. Its key is known from the start. That is what lets merging contexts, removing duplicates and applying
the key style run without rendering anything.

The cost is that a mutable value can change between the call and the write.

## Two ways to describe a type

`derives` builds the JSON itself and needs no JSON library. `fromEncoders` uses the codec the type already has, so the
log matches what the application sends elsewhere. Both exist because both kinds of type exist, often in one application,
and each type picks its own.

## A backend implements four methods

`withContext`, `emit`, `enabled` and `unit`. The twenty-four methods per level are `final` and end in `emit`, so a
backend cannot get one of them wrong.

`LogRecord` is where a call becomes its final set of fields: context merged, keys in the configured style, duplicates and
reserved names resolved, `source` added. It is public, together with `LoggingFactory`, `Delay`, `Position`,
`LogMessage.render` and `StructuredJson`, so a backend written elsewhere gets the same rules by calling it. These rules
had once quietly drifted apart between the four backends here, which is why one
[conformance suite](CONTRIBUTING.md#backend-conformance) now runs against all that can pass it.

`emitWith` logs one record with an extra context. Its default creates a logger for the record; a backend can override it
to merge the context instead, and every shipped one does, which keeps `Logging.contextual` cheap.

## How a value reaches each backend

A value arrives as a string of JSON that is already rendered. To come out as an object it has to be put into the line
as it is, without being escaped again, and each backend has its own way to allow that.

* **logback** gets one logstash marker per record. `LogstashEncoder` asks the marker to write its fields, and it writes
  each JSON string raw. The rendering happens at that moment, so an appender that prints only text never causes it, and
  several encoders share one result.
* **log4j2** gets a `MapMessage`, which is a `MultiformatMessage`. Its JSON form is ours and writes the values raw, so the
  `message` resolver of `JsonTemplateLayout` shows real objects without a custom resolver.
* **slf4j** is a facade whose key-value pairs have no notion of raw JSON. The values go in as strings, and the provider
  does with them what it does. A backend cannot promise more here, so it does not.
* **The console** writes the whole line itself.

## Writes are synchronous

There is no queue inside `logging4s`. A log call is `Delay[F].delay { render; write }`, and it writes on the thread that
runs it.

**Asynchrony is the job of your logging framework.** logback's `AsyncAppender` and log4j2's `AsyncAppender` and
`AsyncLogger` already do it well. A second queue in the core would add double buffering and one more place to lose
records on a sudden shutdown.

**If the sink can block, `Delay` is the place to say so.** An instance built on `blocking` keeps the application running
while a write waits. It costs a change of thread per record, which for a fast sink can exceed the cost of the write, so
it is a choice to make on purpose and not a default. [Runtimes](docs/runtimes.md#a-sink-that-can-block) shows how.

## `off` is a threshold, not a level

`Level` has the five levels one can log at. The console configuration holds a `Threshold`, `Threshold.Off` or
`Threshold.At(level)`, so that no backend has to answer what it means to *write* a record at level "off". The other
backends need nothing here: they ask logback, log4j2 or the slf4j provider, which have an `OFF` of their own.

## Old Jackson versions are not overridden

`play-json`, `weepickle` and `fabric` bring Jackson versions with published advisories. `logging4s` only writes JSON, and
it does not force a newer version, because `jackson-module-scala`, which Play applications use, refuses to start next to
a `jackson-databind` of another minor version. [COMPATIBILITY.md](COMPATIBILITY.md#advisories-in-old-jackson-versions)
shows how an application can raise it.

## A new organization is a major version

Moving from `org.logging4s` to `now.sendline` changed no class, and MiMa agrees, so by the letter of semver it could have
been `6.1.1`. It is `7.0.0` because a build tool sees a new organization as a new library. It will not evict
`org.logging4s` `6.1.0` in favour of `now.sendline` `6.1.1`, and with both in a graph the same classes come from two jars,
in classpath order, with no warning. That is a change the user has to make by hand, in `build.sbt`, and a version bump
that looks routine would hide it.

The package stays `logging4s`. Renaming it would turn a one-line change in the build into an edit of every import.

`org.logging4s` `7.0.0` is a relocation, which Maven and Coursier follow to the `now.sendline` module of the same name and
version. That was checked with sbt `2.0.12`, by resolving `org.logging4s:logging4s-logback_3:7.0.0` from a scratch
repository and getting the `now.sendline` jars. A relocation cannot reach back: a build pinned to `6.1.0` under
`org.logging4s` stays there until someone edits it.

## Known limitations

* `source` is a file name and a line, so two files of one name in different packages look the same.
* In the message text a collection of objects joins its elements with a comma, which most styles also put between fields:
  `[id -> (1), name -> (John),id -> (2), name -> (Jane)]`. `PlainValuesStyle.CurlyMap` puts each object in braces. For the
  exact structure read the JSON.
* With `ZIO` the write is suspended inside the `Delay` instance of `logging4s`, so the `Trace` that `ZIO` records for it, in
  a fiber dump or an execution trace, points there and not at your call. `source` is not affected.
