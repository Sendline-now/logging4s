# Configuration

[← back to the README](../README.md) · [all guides](README.md)

One `LoggableEncodingConfig` controls how values and keys are written. A default is always there. To change it, define a
`given` once:

```scala
import logging4s.core.config.*

object LoggingConfig:
  given LoggableEncodingConfig =
    LoggableEncodingConfig(
      keyNameStyle = KeyNameStyle.CamelCase,
      plainValuesStyle = PlainValuesStyle.Logfmt,
    )
```

**Import it in two places: where your models are declared and where your loggers are created.** The next section says
why.

* [Where the configuration is read](#where-the-configuration-is-read)
* [Keys and fields](#keys-and-fields)
* [The message](#the-message)
* [JSON shapes](#json-shapes)

The console backend has settings of its own, for levels and colors; see [The console](backends.md#the-console).

## Where the configuration is read

* **The backend** reads the configuration in scope where a logger is created. It decides the top-level keys, the message
  and what happens to absent values.
* **A `Loggable`** captures the configuration in scope where the instance is defined. That covers everything inside a
  derived type, a tuple, a `Map` or a type logged with `fromEncoders`.

So a model with `derives Loggable` in another module keeps that module's configuration, whatever the application sets.

## Keys and fields

| Field | Default | Effect |
| --- | --- | --- |
| `keyNameStyle` | `SnakeCase` | how every key is written: `AsIs`, `SnakeCase`, `KebabCase`, `CamelCase` or `PascalCase`. The keys of a `Map` and of a codec's JSON are left alone |
| `includeSourcePosition` | `true` | adds the [call site](logging.md#the-call-site) as `source` |
| `omitAbsentValues` | `false` | `true` drops an absent value instead of writing `null`: `None`, `Some(None)`, `Unit` and kyo's `Absent`, as a value of the record or as a field of a derived type. The value is not rendered to find out |

## The message

| Field | Default | Effect |
| --- | --- | --- |
| `includeValuesInMessage` | `true` | `false` leaves the message as your static text, and the values only as fields. Each value is then rendered once and not twice, which suits a pipeline that reads only the JSON. A cause is still described in the message, and the plain format of the console still prints the values |
| `plainValuesStyle` | `Arrow` | how values are written after the message, see below |
| `plainTupleStyle` | `AsScala` | how a tuple is written: `AsScala` `(1, a)`, `AsArray` `[1, a]`, `Bare` `1, a`, `Braces` `{1, a}` |

`PlainValuesStyle` for `id = 1` and `name = "John"`:

| Style | Text |
| --- | --- |
| `Arrow` | `id -> (1), name -> (John)` |
| `ArrowBare` | `id -> 1, name -> John` |
| `Logfmt` | `id=1 name=John`, with quotes around a value that needs them |
| `KeyValueComma` | `id=1, name=John` |
| `Colon` | `id: 1, name: John` |
| `Bracketed` | `[id=1] [name=John]` |
| `Parens` | `id(1) name(John)` |
| `CurlyMap` | `{id=1, name=John}` |

A list of objects joins them with a comma, which most styles also put between fields. `CurlyMap` is the one that shows
where each object ends.

## JSON shapes

| Field | Default | Effect |
| --- | --- | --- |
| `jsonTupleAsArray` | `true` | a tuple is `[1,"a"]`; `false` makes it `{"int":1,"string":"a"}`. The same for `cats.data.Ior.Both` |
| `mapAsObject` | `true` | a `Map` is `{"a":1}`; `false` makes it `[["a",1]]`, a list of pairs, which `jsonTupleAsArray` then applies to |
| `sumTypeDiscriminator` | `None` | `Some("type")` makes every variant of a derived sum type an object that leads with its name, `{"type":"Card",…}`; see [Derivation](loggable.md#derivation) |
