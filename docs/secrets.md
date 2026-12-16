# Secrets

[← back to the README](../README.md) · [all guides](README.md)

Wrap a secret in a type that can only be logged as a mask, and it is safe wherever it appears:

```scala
final case class Secret(value: String)

object Secret:
  given Loggable[Secret] = Loggable[String].contramap[Secret](_.value, "secret").redacted()

final case class Database(uri: String, password: Secret) derives Loggable

log.info("connecting", Database("mongodb://host/db", Secret("hunter2")))
// "database":{"uri":"mongodb://host/db","password":"***"}
```

The mask applies to the structured field, to the message and to [multi-line values](logging.md#multi-line-values).

* [Which tool to use](#which-tool-to-use)
* [Where a secret can still get through](#where-a-secret-can-still-get-through)
* [Log forging](#log-forging)

## Which tool to use

| You want to | Use |
| --- | --- |
| mask a type everywhere it is logged | `redacted()` on its `Loggable` |
| leave a field out of one type | `Loggable.deriving[A].hide(_.field).derived` |
| mask a field of one type | `.mask(_.field)(MaskMode.Fixed("***"))` |
| show a part, as for a card number | `.mask(_.field)(MaskMode.KeepLast(4))` |
| keep values out of the message text altogether | `includeValuesInMessage = false` in the [configuration](configuration.md) |

`redacted`, `hide` and `MaskMode.Fixed` never read the value. `MaskMode.Full` replaces every character, so it gives away
the length. The other modes are described in [Per-field policies](loggable.md#per-field-policies).

`mapPlain` is not one of these tools: it changes the message and leaves the field as it was.

## Where a secret can still get through

* **`derives Loggable` on the secret type itself.** It renders the value like any other field. `toString` is not used,
  so overriding it does not help.
* **A codec.** A type logged with `fromEncoders` is rendered by its codec, the types nested in it too, and their
  `Loggable`s are not asked, `redacted` ones included. Leave the field out in the codec.
* **An exception.** A cause is logged with its message and stack trace, and a `Throwable` value with its message. If that
  message may carry a secret, do not log the exception as it is.
* **A `URI` or `URL`.** It is rendered in full, with the user info and the query string, so `mongodb://user:pass@host`
  shows the password.
* **The message and `JsonString(…)`.** Both are written as given.

A value that fails to render shows the class of the error and not its message, which could quote the value.

## Log forging

Control characters inside a value are escaped in the message text: line breaks (`\n`, `\r`), terminal escape sequences
(`\u001b`) and the Unicode line separators. So is the message of a cause, which often carries user input. A value can
therefore never start a second line in a plain-text log and pass for a record. The structured fields are JSON and escape
them anyway. Your own static message is left as written.
