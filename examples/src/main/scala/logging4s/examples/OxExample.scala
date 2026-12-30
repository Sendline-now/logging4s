package logging4s.examples

import java.util.UUID

import ox.{Ox, OxApp, par}

import logging4s.core.Logging
import logging4s.core.syntax.all.*
import logging4s.ox.{Direct, OxLoggingContext}

import logging4s.ox.OxInstances.given
import logging4s.logback.LogbackInstances.given

object OxExample extends OxApp.Simple:

  def run(using Ox): Unit =
    val logging = Logging.contextual(Logging.create[Direct]("OxExampleLogging"))

    def createUser(name: String, age: Int)(using Ox): User =
      val user = User(UUID.randomUUID(), name, age)
      logging.info("User created", user)
      user

    val (johnShow, daenerys) =
      OxLoggingContext.scoped("signup".asLogValue("operation")):
        par(createUser("John Show", 22), createUser("Daenerys Targaryen", 22))

    logging.info("All users created", Seq(johnShow, daenerys))
