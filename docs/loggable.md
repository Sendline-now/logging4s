# Loggable

[← back to the README](../README.md) · [all guides](README.md)

A `Loggable[A]` says how an `A` is logged. Every value you log needs one, and for your own types `derives` is usually
all it takes:

```scala
final case class Point(x: Int, y: Int) derives Loggable

log.info("moved", Point(1, 2))
// "message":"moved: point -> (x -> (1), y -> (2))"   "point":{"x":1,"y":2}
```

* [The type class](#the-type-class)
* [Derivation](#derivation)
* [Named tuples](#named-tuples)
* [From an existing codec](#from-an-existing-codec)
* [By hand](#by-hand)
* [Adapting an existing instance](#adapting-an-existing-instance)
* [Per-field policies](#per-field-policies)
* [Built-in types and their keys](#built-in-types-and-their-keys)

## The type class

```scala
trait Loggable[A]:
  def key: ValueKey            // the name the value logs under
  def json(a: A): JsonString   // the structured field
  def plain(a: A): PlainString // the text in the message
  def isAbsent(a: A): Boolean  // false by default; read by omitAbsentValues
```

`ValueKey`, `JsonString` and `PlainString` are opaque types over `String`. There are four ways to get an instance:

| | Use it when |
| --- | --- |
| `derives Loggable`, or `Loggable.derived` | the type has no codec |
| `Loggable.fromEncoders` | the type already has a JSON codec |
| `Loggable.deriving[A]….derived` | a derived type needs a field hidden, masked, renamed or flattened |
| `Loggable.make` | you write both forms yourself |

Each takes the key from the type name, `User` → `user`, or from you as the first argument: `Loggable.derived[User]("account")`.

## Derivation

```scala
final case class Address(city: String, zip: String) derives Loggable
final case class Customer(name: String, address: Address) derives Loggable

enum Payment derives Loggable:
  case Card(last4: String)
  case Cash
```

Every field type needs its own `Loggable`. No JSON library is involved.

* **A case class** is an object keyed by its field names, written in the configured
  [`keyNameStyle`](configuration.md). One without fields is `{}`.
* **A sum type** renders as the variant it holds. A `case object` or an enum case without parameters is its name.
* **To tell the variants apart**, set `sumTypeDiscriminator = Some("type")` in the [configuration](configuration.md).
  Every variant then leads with its name, `{"type":"Card","last4":"4242"}`, and one without fields becomes an object as
  well, `{"type":"Cash"}`, so a search index sees one JSON type. If the variant has a field of that name, the tag takes
  the next free name, `type_2`. A nested hierarchy is tagged once, with the innermost name.
* **A generic case class** derives from the instances of its type arguments: `case class Box[A](value: A) derives Loggable`.
* **All fields of the first parameter list are rendered**, `private val`s included, as `toString` does. Hide one with
  [a policy](#per-field-policies). A case class with a second parameter list does not derive.

## Named tuples

A named tuple needs no declaration, which makes it the lightest way to log a few related fields together:

```scala
log.info("order priced", (currency = "EUR", cents = 1999).asLogValue("price"))
// "price":{"currency":"EUR","cents":1999}
```

Its names go through `keyNameStyle` like the fields of a case class. Named tuples nest, and have no limit on their size.
Plain tuples have instances up to five elements.

## From an existing codec

```scala
import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder

import logging4s.json.circe.CirceInstances.given

final case class Order(id: Long, total: BigDecimal)

object Order:
  given Encoder[Order]  = deriveEncoder
  given Loggable[Order] = Loggable.fromEncoders
```

The field is then exactly what the codec writes: its names, its escaping, and none of the `logging4s` configuration.
Prefer this to `derives` when a codec exists, so that the log matches the rest of the application.

The text in the message comes from a `PlainEncoder[A]` if one is in scope. The runtime modules make one from
`cats.Show`, `zio.prelude.Debug` or `kyo.Render`. Without one, the text is built from the codec's JSON in the configured
style, `id -> (1), total -> (9.99)`, so a field the codec leaves out stays out of the message too.

The modules and imports for the eleven JSON libraries are in [Getting started](getting-started.md#a-json-library).
`json4s` encodes any type by reflection, so a type it cannot open, such as `Instant`, fails when it is rendered and not
when it is compiled.

## By hand

```scala
final case class Money(cents: Long)

given Loggable[Money] =
  Loggable.make(m => JsonString(m.cents.toString), m => PlainString(s"$$${m.cents / 100.0}"))
```

`JsonString(…)` takes JSON as it is. For a string value use `JsonString.quoted(text)`, which adds the quotes and
escapes.

## Adapting an existing instance

```scala
final case class UserId(value: Int)
given Loggable[UserId] = Loggable[Int].contramap(_.value, "user_id")

final case class Password(value: String)
given Loggable[Password] = Loggable[String].contramap[Password](_.value, "password").redacted()
```

* `contramap(f, key)` uses the instance of another type. Without a key it keeps that type's key.
* `redacted(mask)` never renders the value and writes the mask, `***` by default, in both forms. See
  [Secrets](secrets.md).
* `mapPlain(f)` changes the text in the message only.
* `rename(key)` changes the key only.

## Per-field policies

```scala
import logging4s.core.deriving.MaskMode

final case class Account(id: Int, email: String, password: String, address: Address)

object Account:
  given Loggable[Account] =
    Loggable.deriving[Account]
      .hide(_.password)                    // leave the field out
      .mask(_.email)(MaskMode.KeepLast(4)) // show the last four characters
      .rename(_.id, "account_id")          // another key
      .unembed(_.address)                  // put its fields into the parent object
      .derived
```

A selector is checked by the compiler, so it survives a rename and works on a type you do not own. A nested path
(`_.address.city`), a method call, or a member that is not a constructor field does not compile, so a policy never
applies to nothing.

**Masks.** `MaskMode` has four cases:

| Mode | `"4242424242424242"` becomes | Notes |
| --- | --- | --- |
| `Fixed("***")` | `***` | the field is never rendered; use this one for secrets |
| `Full` | `****************` | shows the length |
| `KeepLast(4)` | `************4242` | a value of four characters or fewer is masked in full |
| `KeepFirst(4)` | `4242************` | the same |

**`unembed`** flattens the JSON only; the message keeps the field nested. A field also stays nested when one of its keys
is already taken, so an object never carries a key twice: `{"id":1,"address":{"id":2}}`. For a `Map`, or a type rendered
by a codec, the keys are known only per value, so the same field can be flat in one record and nested in the next. If
you index such a field, give it distinct keys.

## Built-in types and their keys

| Types | Key |
| --- | --- |
| `String`, `Int`, `Long`, `Boolean`, `BigDecimal`, `UUID` and the other scalars | the type name: `string`, `int`, `uuid`, … |
| `Instant`, `java.util.Date`, `LocalTime` and the date-time types | `time` |
| `LocalDate` | `date` |
| `Year`, `YearMonth`, `MonthDay`, `Month`, `DayOfWeek`, `Period` | `year`, `year_month`, `month_day`, `month`, `day_of_week`, `period` |
| `ZoneId`, `ZoneOffset` | `zone` |
| `java.time.Duration`, `FiniteDuration`, `Duration` | `time_ms`, in milliseconds; an infinite `Duration` is `null` |
| `URI`, `URL`, `InetAddress`, `Path`, `Locale`, `Currency` | `uri`, `url`, `ip`, `path`, `locale`, `currency` |
| `Throwable` | `error`: `{"class":…,"message":…}`, with up to five nested `cause`s |
| `Option[A]`, `Some[A]` | the key of `A`; `None` is `null` |
| `Try[A]` | `error_<key of A>`: the value, or the failure as a `Throwable` |
| `Either[A, B]` | the two keys joined, `<a>_<b>`; the value of the side it holds |
| `List`, `Vector`, `Set`, `Seq`, `Array` and other collections of `A` | the plural of the key of `A`: `ints`, `users`. A `Set` is written sorted |
| `Map[K, V]` | `<k>_<v>s`; both being one type, just the plural: `strings` for `Map[String, String]` |

Types from the runtime libraries, such as `NonEmptyList` or `Maybe`, are listed in [Runtimes](runtimes.md#extra-types).

Three cases where you should choose a key yourself:

* Two values of one type share a key, so two timestamps in one call come out as `time` and `time_2`.
* The plural is a simple English one: `child` becomes `childs`.
* A `Map[String, String]` and a `List[String]` are both `strings`. A search index that has seen an object under a key
  rejects an array there.
