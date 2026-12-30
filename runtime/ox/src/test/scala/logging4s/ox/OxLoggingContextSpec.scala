package logging4s.ox

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import ox.{fork, forkUser, never, par, supervised, timeoutOption}

import logging4s.core.Logging
import logging4s.core.syntax.all.*
import logging4s.core.testing.RecordingLogging

import OxInstances.given

import scala.concurrent.duration.DurationInt

class OxLoggingContextSpec extends AnyWordSpec, Matchers:

  "OxLoggingContext" must:
    "add the scoped context to the records made inside the scope only" in:
      val base = RecordingLogging[Direct]()
      val log  = Logging.contextual(base)

      supervised:
        OxLoggingContext.scoped("r-1".asLogValue("request_id"))(log.info("inside"))
        log.info("outside")

      base.recorded.map(_.keys) shouldEqual Vector(Seq("request_id"), Nil)

    "let an inner scope add keys, override a key and give it back on exit" in:
      val base = RecordingLogging[Direct]()
      val log  = Logging.contextual(base)

      OxLoggingContext.scoped("r-1".asLogValue("request_id")):
        log.info("outer")
        OxLoggingContext.scoped("r-2".asLogValue("request_id"), "u-1".asLogValue("user"))(log.info("inner"))
        log.info("outer again")

      base.recorded.map(_.plainOf("request_id")) shouldEqual Vector(Some("r-1"), Some("r-2"), Some("r-1"))
      base.recorded.map(_.plainOf("user")) shouldEqual Vector(None, Some("u-1"), None)

    "carry the context into forks and parallel calls, and not leak the child's back" in:
      val base = RecordingLogging[Direct]()
      val log  = Logging.contextual(base)

      OxLoggingContext.scoped("r-1".asLogValue("request_id")):
        fork(OxLoggingContext.scoped("c".asLogValue("child"))(log.info("child"))).join()
        par(log.info("left"), log.info("right")): Unit
        log.info("parent")

      base.recorded.map(_.keys) shouldEqual Vector(Seq("request_id", "child"), Seq("request_id"), Seq("request_id"), Seq("request_id"))

    "wait for the user forks started inside a scope" in:
      val base = RecordingLogging[Direct]()
      val log  = Logging.contextual(base)

      OxLoggingContext.scoped("r-1".asLogValue("request_id")):
        val _ = forkUser:
          Thread.sleep(50)
          log.info("late")

      base.recorded.map(_.keys) shouldEqual Vector(Seq("request_id"))

    "restore the previous context after a failure and an interruption" in:
      val boom = IllegalStateException("boom")

      OxLoggingContext.scoped("r-1".asLogValue("request_id")):
        intercept[IllegalStateException](OxLoggingContext.scoped("x".asLogValue("failed"))(throw boom)) shouldBe boom
        timeoutOption(50.millis)(OxLoggingContext.scoped("y".asLogValue("stuck"))(never)) shouldBe None
        OxLoggingContext.get.values.map(_.key.value) shouldEqual Seq("request_id")

      OxLoggingContext.get.values shouldBe empty
