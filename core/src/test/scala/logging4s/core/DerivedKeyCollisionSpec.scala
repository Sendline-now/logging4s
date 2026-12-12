package logging4s.core

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.config.LoggableEncodingConfig

final case class Clashing(userId: Int, user_id: Int) derives Loggable

final case class Inner(id: Int, label: String) derives Loggable
final case class OuterClash(id: Int, inner: Inner)
final case class OuterFree(name: String, inner: Inner)

final case class Attributed(id: Int, attrs: Map[String, String])
final case class TwoMaps(first: Map[String, Int], second: Map[String, Int])
final case class Suffixed(a_2: Int) derives Loggable
final case class OuterSuffixed(a: Int, b: Int, inner: Suffixed)
final case class OwnName(address: String) derives Loggable
final case class OuterOwnName(id: Int, address: OwnName)

class DerivedKeyCollisionSpec extends AnyWordSpec, Matchers:

  private def keysOf(json: String): List[String] =
    """"([^"]+)":""".r.findAllMatchIn(json).map(_.group(1)).toList

  "A derived product" must:
    "keep field names unique when two fields normalize to the same key" in:
      val rendered = Loggable[Clashing].json(Clashing(1, 2)).value
      val keys     = keysOf(rendered)

      keys.distinct.size shouldEqual keys.size
      rendered should include("1")
      rendered should include("2")

  "A tuple rendered as an object" must:
    "keep element names unique when two elements share a key" in:
      given LoggableEncodingConfig = LoggableEncodingConfig(jsonTupleAsArray = false)

      val rendered = Loggable[(Int, Int)].json((1, 2)).value
      val keys     = keysOf(rendered)

      keys.distinct.size shouldEqual keys.size
      rendered shouldEqual """{"int":1,"int_2":2}"""

  "unembed" must:
    "fall back to nesting rather than splice a field name the parent already uses" in:
      val loggable = Loggable.deriving[OuterClash].unembed(_.inner).derived

      loggable.json(OuterClash(1, Inner(2, "x"))) shouldEqual """{"id":1,"inner":{"id":2,"label":"x"}}"""

    "still flatten when the inner fields do not collide" in:
      val loggable = Loggable.deriving[OuterFree].unembed(_.inner).derived

      loggable.json(OuterFree("n", Inner(2, "x"))) shouldEqual """{"name":"n","id":2,"label":"x"}"""

    "keep a map nested only when one of its keys is taken" in:
      val loggable = Loggable.deriving[Attributed].unembed(_.attrs).derived

      loggable.json(Attributed(1, Map("id" -> "x"))) shouldEqual """{"id":1,"attrs":{"id":"x"}}"""
      loggable.json(Attributed(1, Map("tag" -> "x"))) shouldEqual """{"id":1,"tag":"x"}"""
      loggable.json(Attributed(1, Map("attrs" -> "x"))) shouldEqual """{"id":1,"attrs":"x"}"""
      loggable.json(Attributed(1, Map.empty)) shouldEqual """{"id":1}"""

    "keep the second of two maps nested when they share a key" in:
      val loggable = Loggable.deriving[TwoMaps].unembed(_.first).unembed(_.second).derived

      loggable.json(TwoMaps(Map("k" -> 1), Map("k" -> 2))) shouldEqual """{"k":1,"second":{"k":2}}"""
      loggable.json(TwoMaps(Map("k" -> 1), Map("n" -> 2))) shouldEqual """{"k":1,"n":2}"""

    "see a taken key however the encoder escapes it, and ignore the same name deeper inside" in:
      given JsonEncoder[Inner] = inner => JsonString(inner.label)
      given Loggable[Inner]    = Loggable.fromEncoders[Inner]
      val loggable             = Loggable.deriving[OuterClash].unembed(_.inner).derived

      loggable.json(OuterClash(1, Inner(2, """{"\u0069d":2}"""))) shouldEqual """{"id":1,"inner":{"\u0069d":2}}"""
      loggable.json(OuterClash(1, Inner(2, """{ "a\"" : {"id":2}, "b": [{"id":"}"}] }"""))) shouldEqual
        """{"id":1, "a\"" : {"id":2}, "b": [{"id":"}"}] }"""

    "know the inner fields behind a renamed, contramapped or plain-mapped instance" in:
      List(Loggable[Inner].rename("custom"), Loggable[Inner].contramap[Inner](identity), Loggable[Inner].mapPlain(identity)).foreach { instance =>
        given Loggable[Inner] = instance

        Loggable.deriving[OuterClash].unembed(_.inner).derived.json(OuterClash(1, Inner(2, "x"))) shouldEqual
          """{"id":1,"inner":{"id":2,"label":"x"}}"""
      }

    "keep nested a field whose name a suffix has already taken" in:
      val loggable = Loggable.deriving[OuterSuffixed].rename(_.b, "a").unembed(_.inner).derived

      loggable.json(OuterSuffixed(1, 2, Suffixed(3))) shouldEqual """{"a":1,"a_2":2,"inner":{"a_2":3}}"""

    "keep the field's own name in plain when an inner field shares it" in:
      val loggable = Loggable.deriving[OuterOwnName].unembed(_.address).derived

      loggable.json(OuterOwnName(1, OwnName("x"))) shouldEqual """{"id":1,"address":"x"}"""
      loggable.plain(OuterOwnName(1, OwnName("x"))) shouldEqual "id -> (1), address -> (address -> (x))"
