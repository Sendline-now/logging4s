package logging4s.benchmarks

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.benchmarks.loggers.Stack

class SetupSpec extends AnyWordSpec, Matchers:
  LogbackWarmup.touch()

  private def keepingStandardOutput(check: => Any): Unit =
    val out = System.out
    try noException should be thrownBy check
    finally System.setOut(out)

  "Every logging stack" must:
    Stack.names.foreach { name =>
      s"write the expected line for each operation, and nothing below the level, on $name" in:
        keepingStandardOutput(Stack.checked(name))
    }

  "Every backend" must:
    Backends.names.foreach { name =>
      s"write five fields and a whole order on $name" in:
        val state = BackendBenchmark()
        state.backend = name
        keepingStandardOutput(state.setup())
    }

  "Every codec" must:
    Codecs.names.foreach { name =>
      s"render the order as JSON and as message text with $name" in:
        val state = CodecBenchmark()
        state.codec = name
        keepingStandardOutput(state.setup())
    }
