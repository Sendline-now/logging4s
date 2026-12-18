package logging4s.benchmarks

import java.nio.charset.StandardCharsets.UTF_8
import java.io.{ByteArrayOutputStream, OutputStream, PrintStream}

final class Sink extends OutputStream:

  private var bytes: Long                              = 0L
  private var recording: Option[ByteArrayOutputStream] = None

  val printStream: PrintStream = PrintStream(this, false, UTF_8)

  def written: Long = bytes

  override def write(byte: Int): Unit =
    bytes += 1
    recording.foreach(_.write(byte))

  override def write(chunk: Array[Byte], offset: Int, length: Int): Unit =
    bytes += length
    recording.foreach(_.write(chunk, offset, length))

  def writeLine(line: String): Unit =
    val encoded = line.getBytes(UTF_8)
    write(encoded, 0, encoded.length)
    write('\n')

  def record(run: => Unit): List[String] =
    val out = ByteArrayOutputStream()
    printStream.flush()
    recording = Some(out)
    try run
    finally
      printStream.flush()
      recording = None
    out.toString(UTF_8).linesIterator.filter(_.nonEmpty).toList
