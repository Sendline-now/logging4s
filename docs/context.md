# Context

[← back to the README](../README.md) · [all guides](README.md)

Context is a set of values added to every record. There are two kinds: values that belong to a logger, and values that
belong to a running effect.

```scala
import logging4s.core.syntax.all.*

val orders = log.withContextValues("orders".asLogValue("component"))

orders.info("order placed", order) // carries component and order
```

* [On a logger](#on-a-logger)
* [On an effect](#on-an-effect)
* [Which value wins](#which-value-wins)
* [Another runtime](#another-runtime)

## On a logger

`withContextValues(values*)` returns a new logger and leaves the old one as it was. `withContext` takes a
`LoggingContext`, and so does `Logging.create(name, context)`:

```scala
val context = LoggingContext("orders".asLogValue("component"), 3.asLogValue("shard"))

Logging.create[IO]("OrderService", context)
```

## On an effect

A request id set by a middleware should reach every record of that request without passing a logger through every call.
Wrap the logger once with `Logging.contextual`, then scope the effect:

```scala
for
  local <- IOLocalContext.make
  base  <- Logging.create[IO]("OrderService")
  log    = Logging.contextual(base)(using local)
  _     <- local.scoped(requestId.asLogValue("request_id")) {
             handle(log, order) // every record inside carries request_id
           }
yield ()
```

The context lives in the runtime's own fiber-local storage, so it follows the effect across threads and into the fibers
it starts.

On `ZIO`, `Kyo` and `ox` the storage is one global value and the `LocalContext` is a `given`, so there is nothing to create:

```scala
import logging4s.zio.ZioInstances.given

val log = Logging.contextual(base)

ZioLoggingContext.scoped(requestId.asLogValue("request_id")) { // any ZIO[R, E, A]
  handle(log, order)
}
```

| Runtime | Storage | Where the `LocalContext` comes from | Scope an effect with |
| --- | --- | --- | --- |
| `cats-effect`, `IO` | `IOLocal` | `IOLocalContext.make`, or `IOLocalContext.from(ioLocal)` over one you share | `local.scoped(values*)(fa)` |
| `cats-effect`, another `F` | `IOLocal` | `IOLocalContext.lifted[F]`, or `IOLocalContext.lift[F](ioLocal)`; `F` needs `LiftIO` and `MonadCancelThrow`, as `Kleisli[IO, R, *]` has | `local.scoped(values*)(fa)` |
| `ZIO` | a `FiberRef` | a `given` for any `ZIO[R, E, *]` | `ZioLoggingContext.scoped(values*)(zio)` |
| `Kyo` | a `Local` | a `given` for any `A < S` | `KyoLoggingContext.scoped(values*)(v)` |
| `ox` | a `ForkLocal` | a `given` for `Direct` | `OxLoggingContext.scoped(values*)(body)` |

* Nested scopes add to each other. An inner scope that sets a key again overrides it until it ends.
* The previous context returns when a scope ends, also after a failure, a cancellation or an interruption.
* On `ox` a scope is a `supervised` scope of its own: it waits for the forks started with `forkUser` inside it and
  interrupts the others when it ends. A fork started in an outer scope keeps the outer context.
* A call below the logger's level does not read the context at all.

## Which value wins

When one key is set in several places, the most specific one is written:

1. a value passed to the call;
2. the context of the effect, the inner scope before the outer;
3. the context of the logger, the later `withContext` before the earlier.

## Another runtime

`LocalContext[F]` has two methods to implement over whatever fiber-local storage your runtime has: `use` reads the
current context, and `scoped` runs an effect with more of it and restores the previous one however the effect ends.
`logging4s-rapid` ships none.
