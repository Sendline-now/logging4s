package logging4s.core

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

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

    "render the encoder's JSON as plain when no PlainEncoder is in scope, so a field it leaves out stays out of the message" in:
      given JsonEncoder[Contact] = c => JsonString(s"""{"firstName":"${c.firstName}"}""")

      Loggable.fromEncoders[Contact].plain(Contact("John", "Doe")) shouldEqual """{"firstName":"John"}"""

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
      loggable.plain(link) shouldEqual loggable.json(link).value
