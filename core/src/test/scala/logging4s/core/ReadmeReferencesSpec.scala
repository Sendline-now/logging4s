package logging4s.core

import java.util.Locale
import java.nio.file.{Files, Path}

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

object ReadmeReferencesSpec:

  private val main = "core/src/main/scala/logging4s/core"

  val known: Map[String, String] = Map(
    "Delay"                  -> s"$main/Delay.scala",
    "IOLocalContext"         -> "runtime/cats/src/main/scala/logging4s/cats/IOLocalContext.scala",
    "JsonString"             -> s"$main/core.scala",
    "KeyNameStyle"           -> s"$main/config/config.scala",
    "KyoLoggingContext"      -> "runtime/kyo/src/main/scala/logging4s/kyo/KyoLoggingContext.scala",
    "Level"                  -> s"$main/Level.scala",
    "LocalContext"           -> s"$main/LocalContext.scala",
    "LogMessage"             -> s"$main/LogMessage.scala",
    "LogRecord"              -> s"$main/LogRecord.scala",
    "Loggable"               -> s"$main/Loggable.scala",
    "LoggableEncodingConfig" -> s"$main/config/config.scala",
    "LoggableValue"          -> s"$main/LoggableValue.scala",
    "Logging"                -> s"$main/Logging.scala",
    "LoggingContext"         -> s"$main/core.scala",
    "MaskMode"               -> s"$main/deriving/deriving.scala",
    "PlainEncoder"           -> s"$main/PlainEncoder.scala",
    "PlainString"            -> s"$main/core.scala",
    "PlainTupleStyle"        -> s"$main/config/config.scala",
    "PlainValuesStyle"       -> s"$main/config/config.scala",
    "Position"               -> s"$main/Position.scala",
    "PrettyStyle"            -> s"$main/config/config.scala",
    "RecordedEvent"          -> s"$main/testing/RecordingLogging.scala",
    "RecordingLogging"       -> s"$main/testing/RecordingLogging.scala",
    "StructuredJson"         -> s"$main/StructuredJson.scala",
    "Threshold"              -> "backend/console/src/main/scala/logging4s/console/ConsoleConfig.scala",
    "ZioLoggingContext"      -> "runtime/zio/src/main/scala/logging4s/zio/ZioLoggingContext.scala",
  )

  val guides: List[Path] =
    Option(Path.of("docs").toFile.listFiles).toList.flatten.map(_.toPath).filter(_.toString.endsWith(".md")).sortBy(_.toString)

  val reference: List[Path] = Path.of("README.md") :: Path.of("DESIGN.md") :: guides

  val linked: List[Path] = reference ::: List("BENCHMARKS.md", "CHANGELOG.md", "COMPATIBILITY.md", "CONTRIBUTING.md").map(Path.of(_))

  def read(document: Path): String = Files.readString(document).replace("\r\n", "\n")

  def shown(document: Path): String = document.toString.replace('\\', '/')

final class ReadmeReferencesSpec extends AnyWordSpec, Matchers:
  import ReadmeReferencesSpec.*

  private val codeBlock  = "(?ms)^[ \\t]*```.*?^[ \\t]*```[ \\t]*$".r
  private val inlineCode = "`([^`\n]+)`".r
  private val member     = raw"(?<![\w.])([A-Z][A-Za-z0-9]*)(?:\[[^\]]*\])?\.([A-Za-z][A-Za-z0-9]*)".r
  private val definition = raw"\b(?:def|val|type|class|object)\s+([A-Za-z][A-Za-z0-9]*)".r
  private val enumCases  = raw"(?m)^\s*case\s+([A-Z][^=\n]*)$$".r
  private val link       = raw"\]\(([^)\s]+)\)".r
  private val heading    = "(?m)^#{1,6} +(.+?) *$".r

  private def members(source: String): Set[String] =
    val text  = Files.readString(Path.of(source))
    val cases = enumCases.findAllMatchIn(text).flatMap(m => raw"\b[A-Z][A-Za-z0-9]*".r.findAllIn(m.group(1)))
    definition.findAllMatchIn(text).map(_.group(1)).toSet ++ cases

  private def named(document: Path): List[(String, String)] =
    val text = read(document)
    val code = codeBlock.findAllIn(text).filter(_.stripLeading.startsWith("```scala")).toList
    val rest = inlineCode.findAllMatchIn(codeBlock.replaceAllIn(text, "")).map(_.group(1)).toList

    (code ++ rest).flatMap(snippet => member.findAllMatchIn(snippet).map(m => (m.group(1), m.group(2)))).distinct

  private def anchors(document: Path): Set[String] =
    heading
      .findAllMatchIn(codeBlock.replaceAllIn(read(document), ""))
      .map(_.group(1).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} _-]", "").replace(' ', '-'))
      .toSet

  private def broken(document: Path): List[String] =
    val prose = inlineCode.replaceAllIn(codeBlock.replaceAllIn(read(document), ""), "")
    val links = link.findAllMatchIn(prose).map(_.group(1)).toList

    links.filterNot(_.contains("://")).filter { target =>
      val (file, anchor) = target.span(_ != '#')
      val path           = if file.isEmpty then document else Option(document.getParent).fold(Path.of(file))(_.resolve(file)).normalize

      !Files.exists(path) || (anchor.nonEmpty && !anchors(path).contains(anchor.drop(1)))
    }

  "the documentation" must:

    "name only members that exist in the code" in:
      val missing =
        for
          document      <- reference
          (owner, name) <- named(document)
          source        <- known.get(owner)
          if !members(source).contains(name)
        yield s"$owner.$name in ${shown(document)}"

      guides.map(shown) should contain allOf ("docs/README.md", "docs/getting-started.md")
      reference.flatMap(named).map(_._1).toSet should contain allElementsOf known.keySet.intersect(Set("Logging", "Loggable", "MaskMode"))
      missing shouldBe empty

    "link only to files and headings that exist" in:
      val links = for document <- linked; target <- broken(document) yield s"$target in ${shown(document)}"

      links shouldBe empty
