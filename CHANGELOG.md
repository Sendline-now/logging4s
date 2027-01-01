# Changelog

[← back to the README](README.md)

Notable changes per release. How to move between versions is in [COMPATIBILITY.md](COMPATIBILITY.md); what is checked
for binary compatibility is in its [policy](COMPATIBILITY.md#the-policy).

This file starts at `1.0.1`. The `0.x` releases came before it and are listed only on
[GitHub](https://github.com/Sendline-now/logging4s/releases). Up to `7.0.0` the organization was `org.logging4s`; from
`7.0.0` on it is `now.sendline`.

## Unreleased

### Changed

- `zio` `2.2.0`, `jsoniter-scala` `2.46.0`, `fabric` `1.30.9`.

## 7.3.0

A minor release. Binary compatible with `7.0.0` and later, checked by MiMa.

### Added

- **`logging4s-ox`, a fifth runtime.** On [ox](https://ox.softwaremill.com) a log call inside a `supervised` scope
  writes at once and returns `Unit`. `OxLoggingContext.scoped` adds values to every record of a scope and of the forks
  started in it. Needs JDK 21. See [Runtimes](docs/runtimes.md) and [Context](docs/context.md#on-an-effect).

### Dependencies

- `cats-effect` `3.7.2`. The build uses sbt `2.1.4`.

## 7.2.1

A patch release. Binary compatible with `7.0.0`, `7.1.0` and `7.2.0`, checked by MiMa.

### Dependencies

- `logback-classic` `1.6.10` and `jackson-databind` `3.3.1`.
- Releases are published from a `v*` tag by GitHub Actions.

## 7.2.0

Binary compatible with `7.0.0`, checked by MiMa. What existing calls render is unchanged.

### Added

- `pretty`: `log.info("config loaded", config.pretty)`, or `config.asLogValue("merger").pretty` under another key, lays the
  value out as indented JSON below the message line, and `config.pretty(PrettyStyle.Yaml)` as YAML. The structured field is
  the same as without it.

### Changed

- `derives` writes a value into one buffer, nested objects and collections included, instead of building a string at
  every level and copying it into the next. An order with a customer, ten lines and a map allocates 2 KB for its JSON
  instead of 12 KB, and 2.7 KB for its text instead of 11 KB; a flat case class of six fields 272 bytes instead of 736.
- `zio` `2.1.28`. The build moves to sbt `2.1.3`.

## 7.1.0

Binary compatible with `7.0.0`, checked by MiMa. Some records render differently; each case is in
[From 7.0 to 7.1](COMPATIBILITY.md#from-70-to-71).

### Security

- **A field behind `MaskMode.Fixed` is never rendered.** It used to be, with the result thrown away, so a `Loggable`
  that failed with the value in its error put that value into the log. Any other mask falls back to `***` when the
  field fails to render.
- **`[failed to render: …]` names the error's class only.** Its message can quote the value.
- `fromEncoders` without a `PlainEncoder` builds the message text from the codec's JSON, so a field the codec leaves
  out no longer shows up in the message.
- `KeepLast(n)` and `KeepFirst(n)` mask a value of `n` characters or fewer in full instead of showing it.
- `logging4s-logback` depends on Jackson `3.3.0`. `logstash-logback-encoder` `9.0` brings `3.0.1`, which has published
  advisories.

### Changed

- One field that fails to render no longer replaces the whole derived object; its siblings are written.
- `level_value` and `@version` are reserved envelope names on every backend.
- `Logging4sEncoder` tells apart two envelope fields configured with one name and warns in logback's status.
- The GitHub Actions workflow moves to `checkout` `v7`, `setup-java` `v6` and `cache` `v6`.

### Fixed

- An object could carry a key twice: when `unembed` spliced a `Map`, a type rendered by a codec or a renamed instance,
  when a suffix met a spliced field, when `Ior.Both` rendered as an object, and when the sum type tag met a field of a
  variant with its own instance.
- `LoggingContext` kept an earlier value when one key came in several spellings (`userId`, `user_id`, `userId`).
- The interpolator evaluated the cause before the holes to its left.
- `Logging4sEncoder` lost the event when the `toString` of a fluent key-value pair threw.
- Many equal keys in one `Map` or one record took quadratic time and memory: 512 masked keys allocated 7 MB.

## 7.0.3

Binary compatible with `7.0.0`, checked by MiMa. The API and the rendered output are unchanged.

### Changed

- `rapid` `2.10.0`, `jsoniter-scala` `2.45.0`, `fabric` `1.30.7`.
- rapid `2.10.0` moves tracing into a separate `rapid-trace` module that `rapid-core` depends on, so `logging4s-rapid`
  brings it in as well. `Delay[Task]` works unchanged.

## 7.0.2

Binary compatible with `7.0.0`, checked by MiMa. The API and the rendered output are unchanged.

### Changed

- `rapid` `2.9.13`, `fabric` `1.30.6`.
- The build moves to sbt `2.1.2`. Its poms were compared with `7.0.1`'s before publishing and, apart from the version,
  are identical.

## 7.0.1

Binary compatible with `7.0.0`, checked by MiMa. The API and the rendered output are unchanged.

### Changed

- `logback` `1.6.8`, `jsoniter-scala` `2.43.0`, `zio-json` `1.1.3`, `zio-prelude` `1.0.0-RC49`, `rapid` `2.9.10`,
  `fabric` `1.30.5`.
- The build moves to sbt `2.1.0`, which publishes without Ivy, and `sbt-pgp` `2.4.0`. The poms were compared with the
  `7.0.0` ones on Central and match in content.
- Published only under `now.sendline`. The `org.logging4s` relocation stays at `7.0.0`.

## 7.0.0

Binary compatible with `org.logging4s` `6.0.0` and `6.1.0`, checked by MiMa. Only the coordinates change; how to move
is in [From 6.1 to 7.0](COMPATIBILITY.md#from-61-to-70).

### Changed

- **Published under `now.sendline`**: `"now.sendline" %% "logging4s-core" % "7.0.0"`. The package is still
  `logging4s`.
- `org.logging4s` `7.0.0` is a relocation to `now.sendline` for every module, so a version bump alone resolves to the
  new organization in Maven and in sbt. Its pom says where the library moved. Nothing more is published under
  `org.logging4s`.
- The repository is [Sendline-now/logging4s](https://github.com/Sendline-now/logging4s), and the site is
  [oss.sendline.now/logging4s](https://oss.sendline.now/logging4s/), built from the README. `logging4s.org` redirects
  there.
- A new logo, in light and dark versions.

## 6.1.0

Binary compatible with `6.0.0`, checked by MiMa. Call sites compile unchanged; what renders differently is in
[From 6.0 to 6.1](COMPATIBILITY.md#from-60-to-61).

### Added

- `LocalContext` for a lifted `F` over `IOLocal`, for any `ZIO[R, E, *]` and for any kyo `A < S`.
- `Logging.emitWith`, which logs one record with an extra context. Every shipped backend overrides it, and logback
  writes one self-rendering marker per record.
- `Loggable` instances for `java.time`, `java.net`, `java.nio` and `java.util` types, `scala.concurrent.duration.Duration`
  and `Try`.
- `RecordedEvent.jsonOf` and `plainOf`.
- `Logging4sEncoder` field names and `includeThread` / `includeMdc` / `includeKeyValuePairs` are configurable from XML.

### Changed

- `LoggableValue` is an `into` target, so call sites no longer need an `implicitConversions` import. `List` and
  `Vector` convert to it directly.
- Direct log calls check the level before evaluating their arguments.
- The console backend describes the cause in the message, like the other backends.
- `fromEncoders` always compiles with a codec, falling back to its JSON for the plain form.
- A case class without fields renders as `{}`, and a fieldless variant as `{"type":…}` under `sumTypeDiscriminator`.
- A `Throwable`'s JSON nests its cause chain, five deep and safe against cycles.
- An interpolated selection is keyed by its path (`user_id`).
- `Unit` is treated as absent.
- A value whose `Loggable` throws renders as `[failed to render: …]` instead of failing the effect.
- Builder selectors that are not constructor fields are rejected at compile time.
- 38–49% fewer bytes allocated per record on every backend.
- sbt `2.0.12`, `jsoniter-scala` `2.42.3`, `borer` `1.19.0`, `fabric` `1.30.4`, `config` `1.4.10`.

### Fixed

- `Some` rendered as an array.
- A `null` MDC value made `Logging4sEncoder` lose the line.

## 6.0.0

How to move is in [From 5.x to 6.0](COMPATIBILITY.md#from-5x-to-60).

### Added

- Fiber-local logging context for cats-effect (`IOLocal`), ZIO (`FiberRef`) and kyo (`Local`).
- `log(level, …)` for a level chosen at runtime.
- `omitAbsentValues` and `sumTypeDiscriminator` in `LoggableEncodingConfig`.
- `MaskMode.Fixed`.
- `Loggable` for `NonEmptyChain`, `NonEmptySeq`, `Validated` and `NonEmptyChunk`, and `Delay[UIO]`.

### Changed

- An interpolated throwable is passed as the cause, so its stack trace is kept.
- Control characters in values are escaped in the message text, against log forging.
- `RecordingLogging` behaves like a backend: call-site values win and keys are normalized.
- Every artifact is compiled with `-release 17`.
- sbt `2.0.11`, `kyo` `1.0.0-RC7`, `logback` `1.6.6`, `slf4j` `2.0.20`, `zio` `2.1.27`, `jsoniter-scala` `2.42.0`,
  `circe` `0.14.17`, `zio-json` `1.1.1`, `fabric` `1.30.3`, `scalacheck` `1.20`.

### Fixed

- Console color auto mode on JDK 22+ for redirected output.
- `Logging4sEncoder` wrote colliding map keys and MDC keys twice; they are suffixed now.
- The internal marker leaked into `LogstashEncoder` tags.

## 5.0.0

How to move is in [From 4.x to 5.0](COMPATIBILITY.md#from-4x-to-50).

### Added

- Named tuples.
- `off` as a console threshold, and a structured-only mode.
- `Logging.noop`, `RecordingLogging` and a backend conformance suite.

### Changed

- Field policies compose, so `rename` no longer silently cancels `mask` or `hide`.
- Every record is prepared through a shared `LogRecord`, so context, deduplication and `source` behave the same in all
  backends.
- Envelope field names are reserved, and keys stay unique everywhere, including inside derived objects and tuples.
- Map keys render from their JSON form, non-finite floats as `null`, logfmt values are quoted, and key styles are
  pinned to `Locale.ROOT`.
- Interpolated log messages are rejected at compile time: the message stays static text, the aggregation key.
- `Logging4sEncoder` reads slf4j fluent key-values; log4j2 keeps the message text on the `StringBuilder` path.
- The deprecated log4j2 `createLogger` is replaced, and the build has zero warnings.

### Fixed

- Recursive types deadlocked on first use; they derive now.
- The ZIO `Debug` plain encoder corrupted every non-string value.

## 4.0.0

How to move is in [From 3.x to 4.0](COMPATIBILITY.md#from-3x-to-40).

### Changed

- **Every module is on Scala 3.9 LTS**, including kyo and rapid, which no longer need a separate Scala version. 4.x
  cannot be consumed from a Scala 3.3 LTS project, which stays on `3.0.x`.
- All `given` definitions use the new Scala 3 syntax.
- `Map` renders as a JSON object instead of an array of pairs; `mapAsObject` falls back to the old form.
- The log interpolator defers rendering, so a backend pays only for the form it reads.
- Field names in derived JSON are escaped once, at instance construction.
- The gap an interpolation hole leaves in the middle of a message is collapsed.
- `zio-json` `1.1.0`, `borer` `1.18.0`, `slf4j` `2.0.19`, `scalatestplus` `3.2.20.0`, `sbt-mima-plugin` `1.2.0`.

## 3.0.0

How to move is in [From 2.x to 3.0](COMPATIBILITY.md#from-2x-to-30).

### Added

- A `source` field with the call site, switchable with `LoggableEncodingConfig(includeSourcePosition = false)`.
- Per-logger level thresholds in the console backend: `logging4s.console.levels { "io.netty" = "warn" }`.
- `Loggable` for `Throwable` and its subtypes, `LocalDate`, `LocalTime`, `OffsetDateTime`, `java.time.Duration` and
  `Array[T]`.
- `Logging.mapK` and `Loggable.mapPlain`.
- MiMa, ScalaCheck checks that every `Loggable` emits parseable JSON, and formatting and macro hygiene in CI.

### Changed

- `Logging[F]` has three abstract members, `emit`, `enabled` and `unit`; the twenty per-level methods are `final`.
  Breaking for custom backends and test doubles.
- `LoggableValue` is a sealed trait that renders lazily, so a suppressed record builds no JSON. Breaking: no `copy`, no
  pattern matching; use `withKey`.
- The log interpolator is gated on the level, so `debug"…"` under `INFO` evaluates neither its expressions nor their
  JSON.
- `Level` moves from `logging4s.console` to `logging4s.core`.
- Context values merge by key instead of being suffixed: a call-site value overrides the context, a later
  `withContext` an earlier one. Duplicates within one call are still suffixed `k`, `k_2`.
- `None` and `Unit` render as JSON `null` instead of an empty string, which produced invalid JSON.
- `LoggableMapMessage` takes `Seq[(String, String)]` instead of `Map`. Breaking.
- Key-name normalization is cached, plain rendering no longer computes a JSON encoding it discards, and log4j2 keeps
  the call site's field order.
- A logger named after an object's type drops the trailing `$`, and `Set` renders deterministically.
- `kyo` `1.0.0-RC6`, with `kyo.IO` migrated to `kyo.Sync`. `logging4s-kyo` needs JDK 25 to compile.

### Fixed

- The logback backend crashed when a call site passed no values, as `info"message with no arguments"` does.
- `Delay[ThrowableEither]` evaluated its thunk twice, which double-logged every record from `Logging.createEither`.
- The interpolator evaluated each interpolated expression twice.
- Context was dropped on messages logged without call-site values in the logback, slf4j and log4j2 backends.
- `ValueKey.combine()` threw on an empty argument list.

## 2.0.1

### Changed

- `logback` `1.6.3`.

## 2.0.0

How to move is in [From 1.x to 2.0](COMPATIBILITY.md#from-1x-to-20).

### Added

- `derives Loggable` / `Loggable.derived`: structural derivation, with no JSON library needed.
- `Loggable.fromEncoders`, which derives a `Loggable` from an existing JSON codec.
- `Loggable.deriving`, a per-field policy builder: `hide`, `mask`, `rename`, `unembed`.
- The log message interpolator `info"user created: $user"`, and `warn`, `error`, `debug`, `trace`.
- `LoggableEncodingConfig`, app-wide: key-name style, tuple and collection rendering.
- `logging4s-console`, a standalone backend writing structured JSON or colored plain text to stdout, with no logging
  framework.
- `Logging4sEncoder` for logback, opt-in: nested JSON in one pass, without Jackson.
- `redacted` masking and `mapPlain`.
- `Loggable` for cats-data `NonEmpty*`, `Chain` and `Ior`, kyo `Maybe`, and more.

### Changed

- log4j2 emits real nested JSON through `JsonTemplateLayout`.
- `Loggable` is created through `derived`, `fromEncoders`, `make` or `deriving`, each with an optional custom key.
  `make` takes `A => JsonString` and `A => PlainString`; the codec-based `make` gives way to `fromEncoders`.
- Value types are wrapped in the opaque `ValueKey`, `JsonString` and `PlainString`.
- Syntax moves into a package: `import logging4s.core.syntax.all.*`.

## 1.0.1

### Added

- `Loggable` for `Char`, `BigDecimal`, `BigInt`, `UUID`, `Instant`, `LocalDateTime`, `ZonedDateTime`,
  `FiniteDuration` and `Either`.
- cats-data `DataInstances` (`NonEmptyList`, `NonEmptyVector`, `NonEmptySet`, `NonEmptyMap`, `Chain`, `Ior`) and
  `CatsCoreInstances`.

### Changed

- `logging4s-core` is split into a backend-agnostic core and the pluggable `logging4s-logback`, `logging4s-log4j2` and
  `logging4s-slf4j` backends.
- `LoggingBackend` is renamed `LoggingFactory`, and backends are created through `Logging.create`.
- Each module's instances trait has its own name (`LogbackInstances`, `Log4j2Instances`, `Slf4jInstances`,
  `CatsInstances`, `ZioInstances`, `KyoInstances`, `CirceInstances`, …), so they compose.
- The `LoggingCats` and `LoggingZio` helper objects are removed.
- `logging4s-logback` no longer depends on scala-logging and uses `org.slf4j.Logger` directly.
