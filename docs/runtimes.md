# Runtimes

[← back to the README](../README.md) · [all guides](README.md)

A runtime module makes the log methods return your effect type. The calls are the same on all of them:

```scala
import logging4s.zio.ZioInstances.given

for
  log <- Logging.create[Task]("Main") // Logging[Task]
  _   <- log.info("user created", User(1, "John"))
yield ()
```

| Module | `F` in `Logging[F]` | Import | [Context of an effect](context.md#on-an-effect) |
| --- | --- | --- | --- |
| `logging4s-cats` | any `F` with `cats.effect.kernel.Sync`, `IO` among them | `logging4s.cats.CatsInstances.given` | `IOLocalContext` |
| `logging4s-zio` | `zio.Task`, `zio.UIO` | `logging4s.zio.ZioInstances.given` | `ZioLoggingContext` |
| `logging4s-kyo` | `KIO`, which is `[A] =>> A < Sync` | `logging4s.kyo.KyoInstances.given` | `KyoLoggingContext` |
| `logging4s-rapid` | `rapid.Task` | `logging4s.rapid.RapidInstances.given` | none |
| `logging4s-ox` | `Direct`, which is `[A] =>> Ox ?=> A` | `logging4s.ox.OxInstances.given` | `OxLoggingContext` |

With `UIO` the write is `ZIO.succeed`, so an exception thrown by the logging framework becomes a defect. With `Task` it
is an ordinary failure.

On `ox` a log call inside a `supervised` scope writes at once and returns `Unit`. `Logging.createUnsafe` does the same
without a scope and without a module; take `logging4s-ox` for the context that follows forks.

* [Without an effect](#without-an-effect)
* [Message text from your type class](#message-text-from-your-type-class)
* [Extra types](#extra-types)
* [Another effect from a logger you have](#another-effect-from-a-logger-you-have)
* [A sink that can block](#a-sink-that-can-block)
* [A runtime of your own](#a-runtime-of-your-own)

## Without an effect

`logging4s-core` covers plain code, so no runtime module is needed:

```scala
val log = Logging.createUnsafe("Main") // writes at once, methods return Unit

for
  log <- Logging.createTry("Main")
  _   <- log.info("user created", User(1, "John"))
yield ()
```

`Logging.createEither` is the same for `Either[Throwable, A]`.

## Message text from your type class

A type logged with [`Loggable.fromEncoders`](loggable.md#from-an-existing-codec) takes its message text from a
`PlainEncoder`. The runtime modules build one from the type class of their ecosystem:

| Module | Type class |
| --- | --- |
| `logging4s-cats` | `cats.Show` |
| `logging4s-zio` | `zio.prelude.Debug` |
| `logging4s-kyo` | `kyo.Render` |

`logging4s.cats.CatsCoreInstances.given` brings the `cats` part alone, without the instance for `cats-effect`.

## Extra types

| Module | Types with a `Loggable` |
| --- | --- |
| `logging4s-cats` | `NonEmptyList`, `NonEmptyVector`, `NonEmptySeq`, `NonEmptySet`, `NonEmptyMap`, `NonEmptyChain`, `Chain`, `Validated`, `Ior` |
| `logging4s-zio` | `NonEmptyChunk` |
| `logging4s-kyo` | `Maybe` |

They render as the standard collection, `Either` or `Option` they correspond to. `Chunk` and the other collections that
are an `Iterable` need no module.

## Another effect from a logger you have

`mapK` turns a `Logging[F]` into a `Logging[G]`, given a way to lift one into the other:

```scala
type App[A] = Kleisli[IO, RequestId, A]

val appLog: Logging[App] = log.mapK[App]([A] => (fa: IO[A]) => Kleisli.liftF[IO, RequestId, A](fa))
```

## A sink that can block

A log call writes on the thread that runs it. `cats-effect` runs it as `Sync[F].delay` and `ZIO` as `ZIO.attempt`, which
both mean short work. That is right for most sinks, and wrong for one that can stop: stdout in a container that nobody
reads fills its buffer, and the write then holds a compute thread. On `ox` it holds only the virtual thread that logs.

The usual answer is your framework's own queue: `AsyncAppender` in logback, `AsyncAppender` or `AsyncLogger` in log4j2.

Where that is not possible, replace the `Delay`, and the library uses yours for every write:

```scala
import logging4s.cats.CatsInstances.given

given Delay[IO] = new:
  override def delay[A](a: => A): IO[A] = IO.blocking(a)
  override val unit: IO[Unit]           = IO.unit
```

Your instance wins over the imported one. The application keeps running while a write waits, at the price of moving to
another thread for each record. With a fast sink that can cost more than the write itself.

## A runtime of your own

A runtime is a `given Delay[F]` with one method to write, `delay[A](a: => A): F[A]`, which suspends `a`. `unit` has a
default and is worth overriding with a constant. For [context that follows an effect](context.md#another-runtime), add a
`LocalContext[F]`.
