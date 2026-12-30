# Contributing to logging4s

Thanks for taking the time to contribute! This document covers what you need to build the project,
run its tests, and where to make changes for common kinds of contributions.

## Building

**JDK 25 is required**, and that is what CI uses. It is not merely a preference: `runtime/kyo` expands
kyo's `Frame` macro inside the compiler, and those class files target Java 25, so an older JDK fails to
compile that module.

The project is built with [sbt](https://www.scala-sbt.org/) 2.x. Every module is on the Scala `3.9 LTS`
release — there is no longer a per-module Scala version to keep track of.

```bash
sbt compile             # compile everything
sbt testFull            # run unit tests for all modules
sbt scalafmtCheckAll    # verify formatting
sbt scalafmtAll         # fix formatting
```

Prefer `testFull` over `test`: sbt 2 consults its action cache for `test` and will replay a previous
run's results instead of re-running suites you just changed.

sbt 2 joins its arguments into a single command string, so several tasks must be one quoted argument
separated by `;` — `sbt "scalafmtCheckAll; testFull"`, never `sbt scalafmtCheckAll testFull`.

To run a single module's tests:

```bash
sbt core/test
sbt "logback/testOnly logging4s.logback.Logging4sEncoderSpec"
```

## Project layout

| Path | What lives there |
| --- | --- |
| `core` | `Loggable` / `Logging` / `LoggableValue`, the opaque `ValueKey` / `JsonString` / `PlainString` value types, derivation (`derives Loggable`, `fromEncoders`, the `deriving` field-policy builder), the log interpolator, and `LoggableEncodingConfig` |
| `backend/logback` | logback `LoggingFactory`, plus the opt-in `Logging4sEncoder` (nested JSON, no Jackson) |
| `backend/log4j2` | log4j2 `LoggingFactory`; real nested JSON via `JsonTemplateLayout` + `LoggableMapMessage` |
| `backend/slf4j` | bare `org.slf4j.Logger` `LoggingFactory` (facade — no structured-JSON guarantee) |
| `backend/console` | standalone stdout/stderr `LoggingFactory` — no third-party logging framework underneath |
| `runtime/cats`, `runtime/zio`, `runtime/kyo`, `runtime/rapid`, `runtime/ox` | `given Delay[F]` per effect runtime |
| `json/circe`, `json/jsoniter`, `json/play`, `json/spray`, `json/json4s`, `json/argonaut`, `json/borer`, `json/upickle`, `json/weepickle`, `json/fabric`, `json/zio` | `given JsonEncoder[A]` bridged from each library's own codec typeclass |
| `examples` | runnable end-to-end examples on logback and console, with cats-effect and ZIO; CI runs each one and checks a line of its output. `ReadmeSnippets.scala` compiles the code shown in the documentation |
| `docs` | the topic guides the README links to |
| `benchmarks` | JMH benchmarks: logging4s next to plain SLF4J, scribe, log4cats and zio-logging, and its backends, JSON libraries and runtimes. `benchmarks/run-linux.sh` runs them and `benchmarks/report.py` writes the tables (results in [BENCHMARKS.md](BENCHMARKS.md)) |

## Adding a new backend

A backend needs a `given LoggingFactory`:

```scala
trait LoggingFactory:
  def create[F[*]: Delay](name: String, context: LoggingContext): F[Logging[F]]
```

See `backend/console` for the smallest reference implementation — it wraps a `println` in
`Delay[F].delay { ... }` with no third-party logging framework underneath.

## Adding a new runtime

A runtime needs a `given Delay[F]` — one method, `delay[A](a: => A): F[A]`. See `runtime/cats` for the
reference implementation.

If the runtime has fiber-local storage, also give it a `LocalContext[F]` — `use` reads the current
`LoggingContext`, `scoped` runs an effect with more context and restores the previous one however the effect
ends — so `Logging.contextual` works for it. `runtime/cats` (`IOLocal`), `runtime/zio` (`FiberRef`) and
`runtime/kyo` (`Local`) are the three shapes to copy.

## Adding a new JSON codec bridge

A bridge needs a `given JsonEncoder[A]`:

```scala
trait JsonEncoder[A]:
  def encode(a: A): JsonString
```

built from whatever encoding typeclass the target library already exposes — see `json/circe` or
`json/jsoniter` for the pattern.

## Tests

- Unit tests cover `Loggable` derivation and instances, the syntax/interpolator, and `LoggingContext`
  directly — no backend required.
- Backends are verified against their **real** serialized output, not mocks: `backend/logback` tests
  attach a real `OutputStreamAppender` and parse the captured bytes with Jackson to assert genuine
  nested JSON (not a double-encoded string); `backend/log4j2` builds a real `JsonTemplateLayout`;
  `backend/console` redirects `System.out`/`System.err`. New backends or codec bridges should follow the
  same "assert on the real bytes" pattern rather than mocking.

## Code style

Formatting is enforced by [scalafmt](https://scalameta.org/scalafmt/) (`.scalafmt.conf`) and checked in
CI. Run `sbt scalafmtAll` before opening a PR. No comments in Scala source unless the *why* is genuinely
non-obvious — well-named identifiers should carry the *what*.

## Documentation

The documentation has three layers:

| Where | What goes there |
| --- | --- |
| [README.md](README.md) | the landing page: what the library is, the quick start, a short tour, the module table and links. Keep it short |
| [docs/](docs/README.md) | one guide per topic, with an index in `docs/README.md`. Every behaviour, limit and default a user can meet is documented here |
| [DESIGN.md](DESIGN.md), [COMPATIBILITY.md](COMPATIBILITY.md), [BENCHMARKS.md](BENCHMARKS.md), [CHANGELOG.md](CHANGELOG.md) | the reasons behind the API, the policy and migration guides, the measurements and the history |

A new feature gets its reference text in the guide for its topic, and a place in the README only if a first-time reader
needs it. A guide starts with a working example, then lists the details, and links back to the README at the top.

The documents are checked in two ways:

- `ReadmeSnippets.scala` in `examples` repeats their Scala code so that it compiles, in one object per document.
- `ReadmeReferencesSpec` in `core` reads the documents themselves. It checks that every `Object.member` they name exists
  in the source that defines it, and that every link to a file or a heading in this repository leads somewhere. A new
  object named in the documentation needs a line in its map.

The site at [oss.sendline.now/logging4s](https://oss.sendline.now/logging4s/) is
built in its own repository from these documents, shared with the other Sendline libraries, so
a change to the docs here is what the site picks up.

## Releasing

Releases publish to Maven Central under `now.sendline`. `7.0.0` goes there twice, as two deployments. The first is the
release itself (`publishSigned`, then `sonaRelease`). The second is a relocation under `org.logging4s`
(`publishRelocation`, then `sonaRelease`): it sets `relocated` for every module, publishes a `pom` naming
`now.sendline` and no jars, and then unsets it. Both stage into `target/sona-staging`, which keeps whatever earlier
releases left there, so empty it before each deployment. No later release publishes under `org.logging4s`.

Each release adds a section at the top of [CHANGELOG.md](CHANGELOG.md), in the same commit as the version bump,
and sets the new version in the install snippets of `README.md` and `docs/`. CI fails when they differ.

## Opening a pull request

- Keep PRs focused — one backend, one codec bridge, one runtime, or one bug fix per PR is easier to
  review than a mix.
- Add or extend tests for anything behavioral you change.
- `sbt "scalafmtCheckAll; testFull"` should pass locally before you push.

## Backend conformance

`core`'s test sources carry a shared `BackendConformance` suite (`logging4s.core.conformance`), and every backend
module depends on them via `core % "compile->compile;test->test"`. A backend implements one method — capture a record
and return its message plus its fields in order — and inherits the contract every backend must satisfy: context
merging, call-site override, key normalization, `source` placement, duplicate-key resolution, and reserved envelope
names.

Add a new backend's conformance spec before anything else; the suite exists because these invariants had quietly
diverged between the four backends, and no per-backend test noticed.

`slf4j` is deliberately outside the suite: it is a facade whose key-value pairs are stringly-typed by definition, so
its field values are not comparable with the other backends'.
