# Testing

[← back to the README](../README.md) · [all guides](README.md)

`RecordingLogging` is a `Logging[F]` that keeps every record in memory. It is part of `logging4s-core`, so a test needs
no logging framework:

```scala
import logging4s.core.testing.RecordingLogging

val log = RecordingLogging[Try]()
service(log)

log.recorded.map(_.message) shouldEqual Seq("user created")
log.recorded.head.jsonOf("user_name") shouldEqual Some("\"John\"")
log.recorded.head.plainOf("user_name") shouldEqual Some("John")
```

`F` is any effect with a `Delay`: `Try`, `Identity`, `IO`, `Task`.

## What a record holds

A record is kept the way a backend would write it: the context is merged in, and the keys are in the configured style
and unique.

| Member of `RecordedEvent` | What it is |
| --- | --- |
| `level`, `message`, `cause` | as passed to the call; `message` is your static text, without the values |
| `fields` | every value of the record, context included |
| `keys` | the names of `fields`, in order |
| `jsonOf(key)`, `plainOf(key)` | one field, as JSON or as message text; `None` if there is no such key |
| `values`, `context` | the same values before they are merged: those of the call, and those of the logger |
| `position` | the [call site](logging.md#the-call-site) |

`valueOf(key)` is the same as `jsonOf(key)`.

## Levels and clearing

`RecordingLogging[F](Level.Info)` ignores `debug` and `trace`; without an argument it records every level. Loggers made
from it with `withContext` record into the same place. `clear()` forgets what was recorded.

To use a [configuration](configuration.md) other than the default, have its `given` in scope when you create it.

## When the log does not matter

`Logging.noop[F]` writes nothing and reports every level as off, so the values passed to it are not even evaluated.
