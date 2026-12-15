package logging4s.core

import java.time.Instant

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.config.{LoggableEncodingConfig, PlainValuesStyle}

class NestedRenderingSpec extends AnyWordSpec, Matchers:

  import NestedRenderingSpec.*

  private def nestedLikeAlone[A](value: A)(using loggable: Loggable[A]): Unit =
    Loggable[List[A]].json(List(value, value)).value shouldEqual s"[${loggable.json(value).value},${loggable.json(value).value}]"
    Loggable[List[A]].plain(List(value, value)).value shouldEqual s"[${loggable.plain(value).value},${loggable.plain(value).value}]"
    Loggable[Option[A]].rename("renamed").json(Some(value)) shouldEqual loggable.json(value)
    Loggable[Option[A]].rename("renamed").plain(Some(value)) shouldEqual loggable.plain(value)

  "A value inside another one" must:
    "render exactly as it does on its own" in:
      nestedLikeAlone(42)
      nestedLikeAlone(Long.MinValue)
      nestedLikeAlone(true)
      nestedLikeAlone(1.0e-7)
      nestedLikeAlone(Double.NaN)
      nestedLikeAlone(0.1f)
      nestedLikeAlone(Float.NegativeInfinity)
      nestedLikeAlone("say \"hi\"\n\u0001")
      nestedLikeAlone(BigDecimal("1E+400"))
      nestedLikeAlone(Instant.EPOCH)
      nestedLikeAlone(Option.empty[Int])
      nestedLikeAlone[Either[String, Int]](Left("no"))
      nestedLikeAlone(Vector(1, 2))
      nestedLikeAlone(Array("a", "b"))
      nestedLikeAlone(Map("a" -> List(1), "b" -> Nil))
      nestedLikeAlone((1, "x"))
      nestedLikeAlone(Item(1, List("a")))

    "use the json and plain of an instance written by hand" in:
      Loggable[List[Custom]].json(List(Custom(1))).value shouldEqual """[{"custom":1}]"""
      Loggable[List[Custom]].plain(List(Custom(1))).value shouldEqual "[custom 1]"

  "A field that fails halfway" must:
    "leave nothing of what it had already written, in every style" in:
      val placeholder = "[failed to render: java.lang.IllegalStateException]"
      val cart        = Cart(7, List(Fragile(1), Fragile(0)), "end")

      Loggable[Cart].json(cart).value shouldEqual s"""{"id":7,"parts":"$placeholder","note":"end"}"""

      PlainValuesStyle.values.foreach { style =>
        given LoggableEncodingConfig = LoggableEncodingConfig(plainValuesStyle = style)

        val expected = style.renderFields(List("id" -> "7", "parts" -> placeholder, "note" -> "end"))
        Loggable.derived[Cart].plain(cart).value shouldEqual expected
      }

object NestedRenderingSpec:

  final case class Item(id: Int, tags: List[String]) derives Loggable

  final case class Custom(id: Int)

  given Loggable[Custom] = Loggable.make("custom")(c => JsonString(s"""{"custom":${c.id}}"""), c => PlainString(s"custom ${c.id}"))

  final case class Fragile(id: Int)

  given Loggable[Fragile] =
    Loggable.LoggableInt.contramap(fragile => if fragile.id == 0 then throw IllegalStateException("broken") else fragile.id, "fragile")

  final case class Cart(id: Int, parts: List[Fragile], note: String) derives Loggable
