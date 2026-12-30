package logging4s.ox

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import ox.supervised

import logging4s.core.{Delay, Logging}

import OxInstances.given
import logging4s.logback.LogbackInstances.given

class OxDirectIntegrationSpec extends AnyWordSpec, Matchers:

  "Ox integration" must:
    "use the given Delay instance and return a plain value" in:
      supervised(Delay[Direct].delay("test_value")) shouldEqual "test_value"

    "not run the thunk until the value is used in a scope" in:
      var evaluations = 0

      val direct: Direct[Int] = Delay[Direct].delay:
        evaluations += 1
        evaluations

      evaluations shouldEqual 0
      supervised(direct) shouldEqual 1
      evaluations shouldEqual 1

    "give a unit that completes with ()" in:
      supervised(Delay[Direct].unit) shouldEqual ()

    "right create a logging instance for direct style" in:
      supervised(Logging.create[Direct]("test")) should not be null
