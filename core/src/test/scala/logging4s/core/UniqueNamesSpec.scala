package logging4s.core

import org.scalacheck.Gen
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks

import logging4s.core.syntax.all.*

class UniqueNamesSpec extends AnyWordSpec, Matchers, ScalaCheckPropertyChecks:

  private val names = Gen.listOf(Gen.oneOf("userId", "user_id", "user_id_2", "user_id_3", "source", "source_2", "level", "level_2", "message"))

  "LogRecord.prepare" must:
    "keep every key unique and every value, whatever the names" in:
      forAll(names) { chosen =>
        val values = chosen.zipWithIndex.map((name, index) => index.asLogValue(name))
        val record = LogRecord.prepare(Nil, values, Position.unknown, LogRecord.ReservedKeys)
        val keys   = record.structured.map(_.key)

        keys.distinct should have size keys.size.toLong
        keys.filter(LogRecord.ReservedKeys.contains) shouldBe empty
        record.values.map(_.json.value) shouldEqual chosen.indices.map(_.toString)
      }

  "UniqueNames" must:
    "keep the first use of a name and step over the names in use" in:
      UniqueNames.of(List("a", "a", "a_2", "a")) shouldEqual List("a", "a_3", "a_2", "a_4")

    "try each suffix once, so many collisions stay linear" in:
      var tried  = 0
      val unique = UniqueNames(suffixed = (name, index) => { tried += 1; s"${name}_$index" })

      (1 to 1000).map(_ => unique.settle("a")).distinct should have size 1000
      tried shouldEqual 999
