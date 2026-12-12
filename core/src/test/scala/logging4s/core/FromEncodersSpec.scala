package logging4s.core

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.config.{LoggableEncodingConfig, PlainValuesStyle}

final case class Contact(firstName: String, lastName: String)

class OpaqueId(val raw: Int)

final case class Link(target: OpaqueId, hops: Int)

class FromEncodersSpec extends AnyWordSpec, Matchers:

  private given JsonEncoder[Contact] =
    c => JsonString(s"""{"firstName":"${c.firstName}","lastName":"${c.lastName}"}""")

  "Loggable.fromEncoders" must:
    "take JSON verbatim from the encoder, never applying keyNameStyle to it" in:
      val loggable = Loggable.fromEncoders[Contact]

      loggable.key shouldEqual "contact"
      loggable.json(Contact("John", "Doe")) shouldEqual """{"firstName":"John","lastName":"Doe"}"""

    "read plain off the encoder's JSON when no PlainEncoder is in scope, so a field it leaves out stays out of the message" in:
      given JsonEncoder[Contact] = c => JsonString(s"""{"firstName":"${c.firstName}"}""")

      Loggable.fromEncoders[Contact].plain(Contact("John", "Doe")) shouldEqual "firstName -> (John)"

    "keep nesting, arrays, escapes and spacing readable in plain" in:
      given JsonEncoder[OpaqueId] = _ => JsonString("""{ "a": {"b": [1, "x\"y\u0041", null, {}]}, "c": [], "d": true }""")

      Loggable.fromEncoders[OpaqueId].plain(new OpaqueId(1)) shouldEqual """a -> (b -> ([1,x"yA,null,])), c -> ([]), d -> (true)"""

    "follow the configured plain style" in:
      given LoggableEncodingConfig = LoggableEncodingConfig(plainValuesStyle = PlainValuesStyle.Colon)

      Loggable.fromEncoders[Contact].plain(Contact("John", "Doe")) shouldEqual "firstName: John, lastName: Doe"

    "show what the encoder wrote as it is when it is not JSON" in:
      List("", "{", "{\"a\"}", "[1,", "1 2", "\"open", "{\"a\":}").foreach { broken =>
        given JsonEncoder[OpaqueId] = _ => JsonString(broken)

        Loggable.fromEncoders[OpaqueId].plain(new OpaqueId(1)) shouldEqual broken
      }

    "render plain structurally with a derived PlainEncoder" in:
      given PlainEncoder[Contact] = PlainEncoder.derived

      Loggable.fromEncoders[Contact].plain(Contact("John", "Doe")) shouldEqual "first_name -> (John), last_name -> (Doe)"

    "use a user-provided PlainEncoder for plain when present" in:
      given PlainEncoder[Contact] = c => PlainString(s"${c.firstName} ${c.lastName}")

      Loggable.fromEncoders[Contact].plain(Contact("John", "Doe")) shouldEqual "John Doe"

    "need no Mirror and no Loggable for the fields" in:
      given JsonEncoder[Link] = l => JsonString(s"""{"target":${l.target.raw},"hops":${l.hops}}""")

      val loggable = Loggable.fromEncoders[Link]
      val link     = Link(new OpaqueId(7), 2)

      loggable.json(link) shouldEqual """{"target":7,"hops":2}"""
      loggable.plain(link) shouldEqual "target -> (7), hops -> (2)"
