# Benchmarks

[← back to the README](README.md)

The [JMH suites](benchmarks/src/main/scala/logging4s/benchmarks) compare `logging4s` with itself: one backend, encoder or
codec against another. There is no third-party logging library here to compare with.

**How to read the numbers.** They come from one developer machine and a single fork. Throughput has error bars of 5–7%
within a run and swings more between runs, so read it as a rough guide and not as a ranking. Bytes per operation
(`-prof gc`) are stable to the byte between runs and say better what a change did.

* [Backends](#backends)
* [Deriving against a codec](#deriving-against-a-codec)
* [A suppressed call](#a-suppressed-call)
* [Running them](#running-them)

## Backends

[BackendsBench](benchmarks/src/main/scala/logging4s/benchmarks/backends/BackendsBench.scala) logs the same event of eight
fields (every scalar type, a list and a nested object) through each backend into a sink that discards it, so only the CPU
work is measured. The values use one `jsoniter` codec everywhere, except in the row with `derives`.

Measured on 6.1, with 6.0 for comparison:

| Configuration | Records per second | Bytes per record | on 6.0 |
| --- | ---: | ---: | ---: |
| `log4j2` with `JsonTemplateLayout`, nested | ~705k | ~4.2 KB | ~7.6 KB |
| `console`, `fromEncoders` with `jsoniter` | ~663k | ~4.3 KB | ~8.6 KB |
| `logback` with `Logging4sEncoder` | ~643k | ~5.3 KB | ~10.3 KB |
| `console`, `derives` | ~606k | ~6.0 KB | ~11.0 KB |
| `log4j2`, message as text | ~510k | ~3.7 KB | ~6.1 KB |
| `logback` with `LogstashEncoder` | ~494k | ~3.9 KB | ~6.2 KB |

* `Logging4sEncoder` runs at about 1.3× the rate of `LogstashEncoder`. It builds the JSON in one pass, straight from the
  event, without Jackson. It allocates more, because it builds the line as a `String` and then encodes it, where
  `LogstashEncoder` writes through Jackson's recycled buffers.
* 6.1 allocates 38–49% fewer bytes per record than 6.0 in every configuration. The message and the JSON line are each
  built in one buffer of about the right size and escaped in place, small lists of values are scanned and not hashed, and
  logback renders the JSON only when an encoder writes it.
* Since 7.2 the two `console` rows are within about 3% of each other in bytes; the next section says why.

## Deriving against a codec

[NestedDerivationBench](benchmarks/src/main/scala/logging4s/benchmarks/NestedDerivationBench.scala) renders an order with a
customer, ten lines and a map. Until 7.2 a derived `Loggable` built a string at every level and copied it into the level
above. Since 7.2 it writes the whole value into one buffer.

| Derived `Loggable` | 7.1 | 7.2 |
| --- | ---: | ---: |
| JSON, bytes | 12 KB | 2 KB |
| JSON, operations per second | ~510k | ~880k |
| message text, bytes | 11 KB | 2.7 KB |
| message text, operations per second | ~550k | ~900k |

A flat case class of six fields takes 272 bytes instead of 736, at the same speed. The output of both versions was
compared on 25,600 random records and is identical.

## A suppressed call

[LevelGateBench](benchmarks/src/main/scala/logging4s/benchmarks/backends/LevelGateBench.scala) measures a `debug` call
under a logger set to `INFO`, and the same call with the level on:

| Call | Operations per second on 6.1 | on 6.0 |
| --- | ---: | ---: |
| interpolator, level off: `debug"event $e"` | ~779M | ~791M |
| direct call, level off | ~793M | ~387M |
| direct call with a value rendered at the call site, level off | ~757M | ~1.5M |
| interpolator, level on | ~444k | ~409k |
| direct call, level on | ~476k | ~406k |

Since 6.1 a call checks the level before it evaluates its arguments, so even a value that the caller renders by hand is
never built, and the three suppressed calls cost the same. Before 3.0 a suppressed `debug` rendered every value to JSON
and cost about a quarter of a real write. With the level on, the check costs nothing one can measure.

The rows with the level off are a floor, about 1.3 ns, and not a field measurement: nothing escapes, so the JIT removes
the allocations altogether. The order of magnitude is what they show.

## Running them

```bash
sbt "benchmarks/Jmh/run -f 1 -wi 5 -i 12 .*BackendsBench.*"
sbt "benchmarks/Jmh/run -f 1 -prof gc .*NestedDerivationBench.*"
sbt "benchmarks/Jmh/run -f 1 .*LevelGateBench.*"
```

On a processor with fast and slow cores, pin the run to the cores of one kind. Otherwise throughput can differ twofold
between runs of the same code.
