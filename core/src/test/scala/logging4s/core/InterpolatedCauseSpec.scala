package logging4s.core

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.syntax.all.*
import logging4s.core.testing.RecordingLogging

class InterpolatedCauseSpec extends AnyWordSpec, Matchers:

  "The logging interpolator" must:
    "pass a throwable hole as the cause, so the backend keeps its stack trace" in:
      val log                 = RecordingLogging[Identity]()
      given Logging[Identity] = log
      val boom                = new IllegalStateException("boom")

      error"payment failed $boom"

      val event = log.recorded.head
      event.cause shouldEqual Some(boom)
      event.keys shouldEqual Nil
      event.message shouldEqual "payment failed"

    "keep the other holes as values next to the cause" in:
      val log                 = RecordingLogging[Identity]()
      given Logging[Identity] = log
      val orderId             = 42
      val boom                = new RuntimeException("boom")

      error"payment failed $orderId $boom"

      val event = log.recorded.head
      event.cause shouldEqual Some(boom)
      event.keys shouldEqual Seq("order_id")

    "use the last throwable hole as the cause and keep the earlier ones as values" in:
      val log                 = RecordingLogging[Identity]()
      given Logging[Identity] = log
      val first               = new RuntimeException("first")
      val second              = new IllegalArgumentException("second")

      warn"retry failed $first then $second"

      val event = log.recorded.head
      event.cause shouldEqual Some(second)
      event.keys shouldEqual Seq("first")

    "evaluate the holes once, left to right, wherever the cause is" in:
      given Logging[Identity] = RecordingLogging[Identity]()
      var order               = Vector.empty[String]

      def traced[A](name: String, value: A): A =
        order :+= name
        value

      error"failed ${traced("id", 1)} ${traced("cause", new RuntimeException("boom"))} ${traced("retry", 2)}"

      order shouldEqual Vector("id", "cause", "retry")

    "evaluate no hole when the level is off" in:
      given Logging[Identity] = Logging.noop[Identity]
      var evaluated           = false

      def failure(): Throwable =
        evaluated = true
        new RuntimeException("boom")

      error"failed ${failure()}"

      evaluated shouldEqual false

    "leave the cause empty when no hole is a throwable" in:
      val log                 = RecordingLogging[Identity]()
      given Logging[Identity] = log
      val attempts            = 3

      info"retried $attempts"

      log.recorded.head.cause shouldEqual None
