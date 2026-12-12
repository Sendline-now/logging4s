package logging4s.core

import scala.compiletime.testing.typeCheckErrors

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.deriving.MaskMode

class LoggableBuilderSpec extends AnyWordSpec, Matchers:
  import LoggableBuilderSpec.*

  "Loggable.deriving builder" must:
    "hide a field from both json and plain" in:
      val loggable = Loggable.deriving[Account].hide(_.cardNumber).derived

      loggable.json(Account(1, "4242")) shouldEqual """{"user_id":1}"""
      loggable.plain(Account(1, "4242")) shouldEqual "user_id -> (1)"

    "mask a field, keeping the last N chars" in:
      val loggable = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.KeepLast(4)).derived

      loggable.json(Account(1, "1234567890")) shouldEqual """{"user_id":1,"card_number":"******7890"}"""
      loggable.plain(Account(1, "1234567890")) shouldEqual "user_id -> (1), card_number -> (******7890)"

    "mask a field fully" in:
      val loggable = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.Full).derived

      loggable.json(Account(7, "42")) shouldEqual """{"user_id":7,"card_number":"**"}"""

    "mask a field with a fixed mask, so the secret's length does not leak" in:
      val loggable = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.Fixed("***")).derived

      loggable.json(Account(7, "42")) shouldEqual """{"user_id":7,"card_number":"***"}"""
      loggable.json(Account(7, "1234567890")) shouldEqual """{"user_id":7,"card_number":"***"}"""
      loggable.plain(Account(7, "1234567890")) shouldEqual "user_id -> (7), card_number -> (***)"

    "mask a value no longer than the part to keep in full" in:
      val last  = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.KeepLast(4)).derived
      val first = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.KeepFirst(4)).derived

      last.json(Account(7, "4242")) shouldEqual """{"user_id":7,"card_number":"****"}"""
      first.json(Account(7, "42")) shouldEqual """{"user_id":7,"card_number":"**"}"""
      MaskMode.KeepLast(-1)("4242") shouldEqual "****"
      MaskMode.KeepFirst(0)("4242") shouldEqual "****"

    "never render a field behind a fixed mask" in:
      var calls = 0

      def counted(value: String): String =
        calls += 1
        value

      given Loggable[String] = Loggable.make[String](value => JsonString.quoted(counted(value)), value => PlainString(counted(value)))
      val loggable           = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.Fixed("***")).derived

      loggable.json(Account(7, "4242")) shouldEqual """{"user_id":7,"card_number":"***"}"""
      loggable.plain(Account(7, "4242")) shouldEqual "user_id -> (7), card_number -> (***)"
      calls shouldEqual 0

    "replace only the field that fails to render, without repeating the error's message" in:
      given Loggable[String] = Loggable.make[String](value => throw new IllegalStateException(value), value => throw new IllegalStateException(value))
      val loggable           = Loggable.derived[Account]

      loggable.json(Account(7, "4242")) shouldEqual """{"user_id":7,"card_number":"[failed to render: java.lang.IllegalStateException]"}"""
      loggable.plain(Account(7, "4242")) shouldEqual "user_id -> (7), card_number -> ([failed to render: java.lang.IllegalStateException])"

    "rename a field's key" in:
      val loggable = Loggable.deriving[Account].rename(_.userId, "uid").derived

      loggable.json(Account(7, "4242")) shouldEqual """{"uid":7,"card_number":"4242"}"""

    "unembed a nested product's fields into the parent JSON" in:
      val loggable = Loggable.deriving[Wrapper].unembed(_.owner).derived

      loggable.json(Wrapper(Account(1, "4242"))) shouldEqual """{"user_id":1,"card_number":"4242"}"""

    "combine several policies" in:
      val loggable =
        Loggable.deriving[Account].rename(_.userId, "uid").mask(_.cardNumber)(MaskMode.KeepFirst(1)).derived

      loggable.json(Account(7, "4242")) shouldEqual """{"uid":7,"card_number":"4***"}"""

    "keep the mask when the same field is also renamed, whatever the order" in:
      val maskThenRename = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.Full).rename(_.cardNumber, "pan").derived
      val renameThenMask = Loggable.deriving[Account].rename(_.cardNumber, "pan").mask(_.cardNumber)(MaskMode.Full).derived

      maskThenRename.json(Account(7, "4242")) shouldEqual """{"user_id":7,"pan":"****"}"""
      renameThenMask.json(Account(7, "4242")) shouldEqual """{"user_id":7,"pan":"****"}"""

      maskThenRename.plain(Account(7, "4242")) shouldEqual "user_id -> (7), pan -> (****)"

    "keep the field hidden when it is also renamed, whatever the order" in:
      val hideThenRename = Loggable.deriving[Account].hide(_.cardNumber).rename(_.cardNumber, "pan").derived
      val renameThenHide = Loggable.deriving[Account].rename(_.cardNumber, "pan").hide(_.cardNumber).derived

      hideThenRename.json(Account(7, "4242")) shouldEqual """{"user_id":7}"""
      renameThenHide.json(Account(7, "4242")) shouldEqual """{"user_id":7}"""

    "let hide win over mask on the same field" in:
      val loggable = Loggable.deriving[Account].mask(_.cardNumber)(MaskMode.Full).hide(_.cardNumber).derived

      loggable.json(Account(7, "4242")) shouldEqual """{"user_id":7}"""

    "let mask win over unembed, so a masked field is never spliced in raw" in:
      val loggable = Loggable.deriving[Wrapper].unembed(_.owner).mask(_.owner)(MaskMode.Full).derived

      loggable.json(Wrapper(Account(1, "4242"))).value should not include "4242"

    "apply a rename to an unembedded field without cancelling the unembed" in:
      val loggable = Loggable.deriving[Wrapper].unembed(_.owner).rename(_.owner, "holder").derived

      loggable.json(Wrapper(Account(1, "4242"))) shouldEqual """{"user_id":1,"card_number":"4242"}"""

  "Loggable.deriving builder selectors" must:
    "reject a nested path, since a policy applies to a field of the type itself" in:
      errorsOf("Loggable.deriving[Person].hide(_.address.city)") should include("Expected a direct field selector like _.field, but got:")

    "reject a lambda that selects nothing, or calls a method" in:
      errorsOf("Loggable.deriving[Account].hide(_ => 1)") should include("Expected a direct field selector like _.field, but got:")
      errorsOf("Loggable.deriving[Account].hide(_.cardNumber.trim())") should include("Expected a direct field selector like _.field, but got:")

    "reject a selector that is not a lambda literal" in:
      errorsOf("val selector: Account => Any = _.userId; Loggable.deriving[Account].hide(selector)") should
        include("Expected a lambda field selector like _.field, but got:")

    "reject a member that is not a constructor field, which no policy would ever reach" in:
      errorsOf("Loggable.deriving[Account].hide(_.productPrefix)") should
        include("Expected a constructor field of Account like _.field, but productPrefix is not one")

object LoggableBuilderSpec:

  inline def errorsOf(inline code: String): String = typeCheckErrors(code).map(_.message).mkString("\n")
