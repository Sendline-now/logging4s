package logging4s.core

import scala.util.Try

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

import logging4s.core.config.{LoggableEncodingConfig, PrettyStyle}
import logging4s.core.deriving.MaskMode
import logging4s.core.syntax.all.*
import logging4s.core.testing.RecordingLogging

class PrettyValueSpec extends AnyWordSpec, Matchers:

  import PrettyValueSpec.*

  private def block(json: String): String =
    LogMessage.render("m", None, Seq(LoggableValue(ValueKey("v"), PlainString("p"), JsonString(json)).pretty))

  private def yaml(json: String): String =
    LogMessage.render("m", None, Seq(LoggableValue(ValueKey("v"), PlainString("p"), JsonString(json)).pretty(PrettyStyle.Yaml))).stripPrefix("m\n")

  "A pretty value" must:
    "follow the message line as indented json, with its masks applied" in:
      LogMessage.render("config loaded", None, Seq(config.asLogValue("config").pretty)) shouldEqual
        """config loaded
          |config: {
          |  "name": "merger",
          |  "db": {
          |    "uri": "mongodb://host/db",
          |    "password": "***"
          |  },
          |  "topics": [
          |    "a",
          |    "b"
          |  ],
          |  "limits": {},
          |  "retries": []
          |}""".stripMargin

    "leave the other values and the cause on the message line" in:
      val values = Seq(1.asLogValue("attempt"), List(1).asLogValue("ids").pretty, 2.asLogValue("total"))

      LogMessage.render("m", Some(RuntimeException("boom")), values) shouldEqual
        "m: class=java.lang.RuntimeException, message=boom, attempt -> (1), total -> (2)\nids: [\n  1\n]"

    "come straight from the value, under the key of its type" in:
      LogMessage.render("m", None, Seq(config.pretty)) shouldEqual LogMessage.render("m", None, Seq(config.asLogValue.pretty))
      config.pretty.key.value shouldEqual "config"

    "follow the one before it, each under its own key" in:
      val record = LogRecord.prepare(Nil, Seq(List(1).pretty, 5.asLogValue("n"), List(2).pretty), Position("A.scala", 1))

      LogMessage.render("m", None, record.values) shouldEqual "m: n -> (5)\nints: [\n  1\n]\nints_2: [\n  2\n]"

    "come from an interpolated value too" in:
      val recording      = RecordingLogging[Try]()
      given Logging[Try] = recording

      info"config loaded ${config.pretty}".get

      recording.recorded.map(event => LogMessage.render(event.message, None, event.values)) shouldEqual
        Seq(LogMessage.render("config loaded", None, Seq(config.pretty)))

    "keep its json and its one-line plain form" in:
      val value = config.asLogValue("config")

      value.pretty.json shouldEqual value.json
      value.pretty.plain shouldEqual value.plain

    "stay pretty when its key is normalized, renamed or suffixed" in:
      val record = LogRecord.prepare(Nil, Seq(1.asLogValue("myKey"), List(1).asLogValue("myKey").pretty), Position("A.scala", 1))

      LogMessage.render("m", None, record.values) shouldEqual "m: my_key -> (1)\nmy_key_2: [\n  1\n]"

    "be left out of the message when values are" in:
      given LoggableEncodingConfig = LoggableEncodingConfig(includeValuesInMessage = false)

      LogMessage.render("config loaded", None, Seq(config.asLogValue("config").pretty)) shouldEqual "config loaded"

    "not let its content or its key forge a line" in:
      val value = Map("a\n2026 ERROR fake" -> "b\r\u2028c\u0085").asLogValue("k\nERROR").pretty

      LogMessage.render("m", None, Seq(value)) shouldEqual
        "m\nk\\nERROR: {\n  \"a\\n2026 ERROR fake\": \"b\\r\\u2028c\\u0085\"\n}"

    "escape a raw line break an instance left in its json" in:
      block("{\"a\":\"x\ny\"}") shouldEqual "m\nv: {\n  \"a\": \"x\\ny\"\n}"

    "ignore the codec's own layout" in:
      block("{ \"a\" : [ ] ,\n\t\"b\" : { \"c\" : 1.5e3 } }") shouldEqual "m\nv: {\n  \"a\": [],\n  \"b\": {\n    \"c\": 1.5e3\n  }\n}"

    "leave punctuation inside strings alone" in:
      block("""{"a":"{x}, [y]: \"z\\"}""") shouldEqual "m\nv: {\n  \"a\": \"{x}, [y]: \\\"z\\\\\"\n}"

    "print text that is not json without failing" in:
      noException should be thrownBy List("", "}", "]]", "{\"a", "\"a\\", "[1,", "oops").foreach(block)

  "A value pretty in yaml" must:
    "follow the message line as a yaml document under its key" in:
      LogMessage.render("config loaded", None, Seq(config.pretty(PrettyStyle.Yaml), 1.asLogValue("n"))) shouldEqual
        """config loaded: n -> (1)
          |config:
          |  name: merger
          |  db:
          |    uri: mongodb://host/db
          |    password: "***"
          |  topics:
          |    - a
          |    - b
          |  limits: {}
          |  retries: []""".stripMargin

    "nest objects and lists inside lists" in:
      yaml("""[{"a":1,"b":{"c":[true,null]}},[1,[2]],[],{}]""") shouldEqual
        """v:
          |  - a: 1
          |    b:
          |      c:
          |        - true
          |        - null
          |  - - 1
          |    - - 2
          |  - []
          |  - {}""".stripMargin

    "quote a string that yaml would read as something else" in:
      val quoted =
        List("", "true", "No", "~", "42", "1.5", "2026-12-16", "- a", "a: b", "a #b", "a:", " a", "a ", "*a", "{a}", "a\"b", "a\\b", "a\nb")
      val plain  = List("merger", "http://host:80/a?b=c&d#e", "/var/log", "Привет, мир", "a:b")

      quoted.foreach(text => yaml(JsonString.quoted(text).value) shouldEqual s"v: ${JsonString.quoted(text).value}")
      plain.foreach(text => yaml(JsonString.quoted(text).value) shouldEqual s"v: $text")

    "not let its content or its key forge a line" in:
      val value = Map("a\n2026 ERROR fake" -> "b\r\u2028c\u0085").asLogValue("k\nERROR").pretty(PrettyStyle.Yaml)

      LogMessage.render("m", None, Seq(value)) shouldEqual
        "m\n\"k\\nERROR\":\n  \"a\\n2026 ERROR fake\": \"b\\r\\u2028c\\u0085\""

    "print text that is not json on one line" in:
      List("", "}", "{\"a", "[1,", "oops]\n").foreach(text => yaml(text).linesIterator.size shouldEqual 1)

object PrettyValueSpec:

  final case class Db(uri: String, password: String)

  object Db:
    given Loggable[Db] = Loggable.deriving[Db].mask(_.password)(MaskMode.Fixed("***")).derived

  final case class Config(name: String, db: Db, topics: List[String], limits: Map[String, Int], retries: List[Int]) derives Loggable

  val config: Config = Config("merger", Db("mongodb://host/db", "hunter2"), List("a", "b"), Map.empty, Nil)
