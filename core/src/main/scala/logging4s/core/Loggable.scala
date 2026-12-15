package logging4s.core

import java.nio.file.Path
import java.net.{InetAddress, URI, URL}
import java.time.{Duration as JavaDuration, *}
import java.util.{Currency, Date, Locale, UUID}

import scala.util.Try
import scala.NamedTuple.NamedTuple
import scala.deriving.Mirror
import scala.concurrent.duration.{Duration, FiniteDuration}

import logging4s.core.config.LoggableEncodingConfig
import logging4s.core.deriving.{macros, LoggableBuilder}

trait Loggable[A]:
  self: Loggable[A] =>

  def key: ValueKey
  def json(a: A): JsonString
  def plain(a: A): PlainString

  def isAbsent(a: A): Boolean = false

  private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit  = sb.append(json(a).value): Unit
  private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit = sb.append(plain(a).value): Unit

  final def rename(updatedKey: String): Loggable[A] =
    new LoggableView[A]:
      override def origin: Loggable[?]      = self
      override val key: ValueKey            = ValueKey(updatedKey)
      override def json(a: A): JsonString   = self.json(a)
      override def plain(a: A): PlainString = self.plain(a)
      override def isAbsent(a: A): Boolean  = self.isAbsent(a)

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit  = self.writeJson(sb, a)
      override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit = self.writePlain(sb, a)

  final def contramap[B](f: B => A, keyName: String = key.value): Loggable[B] =
    new LoggableView[B]:
      override def origin: Loggable[?]      = self
      override val key: ValueKey            = ValueKey(keyName)
      override def json(b: B): JsonString   = self.json(f(b))
      override def plain(b: B): PlainString = self.plain(f(b))
      override def isAbsent(b: B): Boolean  = self.isAbsent(f(b))

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, b: B): Unit  = self.writeJson(sb, f(b))
      override private[logging4s] def writePlain(sb: java.lang.StringBuilder, b: B): Unit = self.writePlain(sb, f(b))

  final def mapPlain(f: String => String): Loggable[A] =
    new LoggableView[A]:
      override def origin: Loggable[?]      = self
      override val key: ValueKey            = self.key
      override def json(a: A): JsonString   = self.json(a)
      override def plain(a: A): PlainString = PlainString(f(self.plain(a).value))
      override def isAbsent(a: A): Boolean  = self.isAbsent(a)

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit = self.writeJson(sb, a)

  final def redacted(mask: String = "***"): Loggable[A] =
    new:
      override val key: ValueKey            = self.key
      override def plain(a: A): PlainString = PlainString(mask)
      override def json(a: A): JsonString   = JsonString.quoted(mask)

private[core] trait LoggableView[A] extends Loggable[A]:
  def origin: Loggable[?]

private[logging4s] trait BufferedLoggable[A] extends Loggable[A]:
  override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit
  override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit

  private var lastLength: Int = 64

  override def json(a: A): JsonString   = JsonString(rendered(writeJson(_, a)))
  override def plain(a: A): PlainString = PlainString(rendered(writePlain(_, a)))

  private inline def rendered(inline write: java.lang.StringBuilder => Unit): String =
    val sb = new java.lang.StringBuilder(lastLength + lastLength / 8)
    write(sb)
    lastLength = math.min(sb.length, BufferedLoggable.MaxExpectedLength)
    sb.toString

private object BufferedLoggable:
  val MaxExpectedLength = 4096

private[core] final class ElementsLoggable[C, T](element: Loggable[T], elements: C => Iterable[T]) extends BufferedLoggable[C]:
  override val key: ValueKey = element.key.pluralized

  override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: C): Unit  = write(sb, a)(element.writeJson)
  override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: C): Unit = write(sb, a)(element.writePlain)

  private inline def write(sb: java.lang.StringBuilder, a: C)(inline append: (java.lang.StringBuilder, T) => Unit): Unit =
    val values = elements(a).iterator
    var first  = true
    sb.append('['): Unit

    while values.hasNext do
      if !first then sb.append(','): Unit
      append(sb, values.next())
      first = false

    sb.append(']'): Unit

object Loggable extends LoggableMidPriority:
  inline def apply[A](using instance: Loggable[A]): Loggable[A] = instance

  inline def derived[A](using Mirror.Of[A]): Loggable[A] = macros.derived[A]

  inline def derived[A](key: String)(using Mirror.Of[A]): Loggable[A] = macros.derived[A].rename(key)

  def deriving[A]: LoggableBuilder[A] = LoggableBuilder(Map.empty, None)

  def deriving[A](key: String): LoggableBuilder[A] = LoggableBuilder(Map.empty, Some(key))

  inline def fromEncoders[A](using JsonEncoder[A]): Loggable[A] = macros.fromEncoders[A]

  inline def fromEncoders[A](key: String)(using JsonEncoder[A]): Loggable[A] = macros.fromEncoders[A](key)

  inline def make[A](json: A => JsonString, plain: A => PlainString): Loggable[A] =
    makeWith(macros.typeName[A])(json, plain)

  def make[A](key: String)(json: A => JsonString, plain: A => PlainString): Loggable[A] =
    makeWith(key)(json, plain)

  private def makeWith[A](keyName: String)(encode: A => JsonString, show: A => PlainString): Loggable[A] =
    new:
      override val key: ValueKey            = ValueKey(keyName)
      override def json(a: A): JsonString   = encode(a)
      override def plain(a: A): PlainString = show(a)

  private def fromAnyVal[A <: AnyVal](keyName: String)(append: (java.lang.StringBuilder, A) => Any): Loggable[A] = new:
    override val key: ValueKey            = ValueKey(keyName)
    override def json(a: A): JsonString   = JsonString(a.toString)
    override def plain(a: A): PlainString = PlainString(a.toString)

    override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit  = append(sb, a): Unit
    override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit = append(sb, a): Unit

  given LoggableString: Loggable[String] = new:
    override val key: ValueKey                 = ValueKey("string")
    override def plain(a: String): PlainString = PlainString(a)
    override def json(a: String): JsonString   = JsonString.quoted(a)

    override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: String): Unit = JsonString.appendQuoted(sb, a): Unit

  given LoggableByte: Loggable[Byte]   = LoggableInt.contramap(_.toInt, "byte")
  given LoggableShort: Loggable[Short] = LoggableInt.contramap(_.toInt, "short")

  given LoggableChar: Loggable[Char] = LoggableString.contramap(_.toString, "char")

  given LoggableBoolean: Loggable[Boolean] = fromAnyVal("boolean")(_.append(_))
  given LoggableInt: Loggable[Int]         = fromAnyVal("int")(_.append(_))
  given LoggableLong: Loggable[Long]       = fromAnyVal("long")(_.append(_))

  given LoggableFloat: Loggable[Float] = new:
    override val key: ValueKey                = ValueKey("float")
    override def plain(a: Float): PlainString = PlainString(a.toString)
    override def json(a: Float): JsonString   = if a.isFinite then JsonString(a.toString) else JsonString.Null

    override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: Float): Unit = sb.append(a): Unit
    override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: Float): Unit  =
      if a.isFinite then sb.append(a): Unit else sb.append(JsonString.Null.value): Unit

  given LoggableDouble: Loggable[Double] = new:
    override val key: ValueKey                 = ValueKey("double")
    override def plain(a: Double): PlainString = PlainString(a.toString)
    override def json(a: Double): JsonString   = if a.isFinite then JsonString(a.toString) else JsonString.Null

    override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: Double): Unit = sb.append(a): Unit
    override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: Double): Unit  =
      if a.isFinite then sb.append(a): Unit else sb.append(JsonString.Null.value): Unit

  given LoggableBigDecimal: Loggable[BigDecimal] = new:
    override val key: ValueKey                     = ValueKey("bigdecimal")
    override def plain(a: BigDecimal): PlainString = PlainString(a.toString)
    override def json(a: BigDecimal): JsonString   = JsonString(a.toString)

  given LoggableBigInt: Loggable[BigInt] = new:
    override val key: ValueKey                 = ValueKey("bigint")
    override def plain(a: BigInt): PlainString = PlainString(a.toString)
    override def json(a: BigInt): JsonString   = JsonString(a.toString)

  given LoggableUUID: Loggable[UUID] = LoggableString.contramap(_.toString, "uuid")

  given LoggableInstant: Loggable[Instant] = LoggableString.contramap(_.toString, "time")

  given LoggableLocalDateTime: Loggable[LocalDateTime] = LoggableString.contramap(_.toString, "time")

  given LoggableZonedDateTime: Loggable[ZonedDateTime] = LoggableString.contramap(_.toString, "time")

  given LoggableLocalDate: Loggable[LocalDate] = LoggableString.contramap(_.toString, "date")

  given LoggableLocalTime: Loggable[LocalTime] = LoggableString.contramap(_.toString, "time")

  given LoggableOffsetDateTime: Loggable[OffsetDateTime] = LoggableString.contramap(_.toString, "time")

  given LoggableFiniteDuration: Loggable[FiniteDuration] = LoggableLong.contramap(_.toMillis, "time_ms")

  given LoggableJavaDuration: Loggable[JavaDuration] = LoggableLong.contramap(_.toMillis, "time_ms")

  given LoggableYear: Loggable[Year]             = LoggableInt.contramap(_.getValue, "year")
  given LoggableYearMonth: Loggable[YearMonth]   = LoggableString.contramap(_.toString, "year_month")
  given LoggableMonthDay: Loggable[MonthDay]     = LoggableString.contramap(_.toString, "month_day")
  given LoggableMonth: Loggable[Month]           = LoggableString.contramap(_.toString, "month")
  given LoggableDayOfWeek: Loggable[DayOfWeek]   = LoggableString.contramap(_.toString, "day_of_week")
  given LoggablePeriod: Loggable[Period]         = LoggableString.contramap(_.toString, "period")
  given LoggableZoneOffset: Loggable[ZoneOffset] = LoggableString.contramap(_.getId, "zone")
  given LoggableDate: Loggable[Date]             = LoggableInstant.contramap(_.toInstant, "time")

  given LoggableURI: Loggable[URI]                 = LoggableString.contramap(_.toString, "uri")
  given LoggableURL: Loggable[URL]                 = LoggableString.contramap(_.toString, "url")
  given LoggableInetAddress: Loggable[InetAddress] = LoggableString.contramap(_.getHostAddress, "ip")
  given LoggablePath: Loggable[Path]               = LoggableString.contramap(_.toString, "path")
  given LoggableLocale: Loggable[Locale]           = LoggableString.contramap(_.toLanguageTag, "locale")
  given LoggableCurrency: Loggable[Currency]       = LoggableString.contramap(_.getCurrencyCode, "currency")

  private[core] val anyThrowable: Loggable[Throwable] = new:
    override val key: ValueKey = ValueKey("error")

    override def plain(e: Throwable): PlainString =
      PlainString(s"class=${e.getClass.getName}, message=${e.getMessage}")

    override def json(e: Throwable): JsonString = throwableJson(e, e :: Nil)

  private val CauseDepth = 5

  private def throwableJson(e: Throwable, chain: List[Throwable]): JsonString =
    val described = List(
      "class"   -> JsonString.quoted(e.getClass.getName),
      "message" -> Option(e.getMessage).fold(JsonString.Null)(JsonString.quoted),
    )
    val cause     = e.getCause

    if cause == null || chain.sizeIs > CauseDepth || chain.exists(_ eq cause) then JsonString.obj(described*)
    else JsonString.obj((described :+ ("cause" -> throwableJson(cause, cause :: chain)))*)

  given LoggableUnit: Loggable[Unit] =
    new:
      override val key: ValueKey               = ValueKey("unit")
      override def plain(u: Unit): PlainString = PlainString("")
      override def json(u: Unit): JsonString   = JsonString.Null
      override def isAbsent(u: Unit): Boolean  = true

  given LoggableOption: [T] => (L: Loggable[T]) => Loggable[Option[T]] =
    new:
      override val key: ValueKey                    = L.key
      override def plain(t: Option[T]): PlainString = t.fold(PlainString(""))(L.plain)
      override def json(t: Option[T]): JsonString   = t.fold(JsonString.Null)(L.json)
      override def isAbsent(t: Option[T]): Boolean  = t.forall(L.isAbsent)

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, t: Option[T]): Unit =
        if t.isEmpty then sb.append(JsonString.Null.value): Unit else L.writeJson(sb, t.get)

      override private[logging4s] def writePlain(sb: java.lang.StringBuilder, t: Option[T]): Unit =
        if t.nonEmpty then L.writePlain(sb, t.get)

  given LoggableNone: Loggable[None.type] =
    new:
      override val key: ValueKey                    = ValueKey("none")
      override def plain(n: None.type): PlainString = PlainString("")
      override def json(n: None.type): JsonString   = JsonString.Null
      override def isAbsent(n: None.type): Boolean  = true

  given LoggableEither: [A, B] => (AL: Loggable[A], BL: Loggable[B]) => Loggable[Either[A, B]] =
    new:
      override val key: ValueKey                       = ValueKey.combine(AL.key, BL.key)
      override def plain(e: Either[A, B]): PlainString = e.fold(AL.plain, BL.plain)
      override def json(e: Either[A, B]): JsonString   = e.fold(AL.json, BL.json)

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, e: Either[A, B]): Unit =
        e.fold(AL.writeJson(sb, _), BL.writeJson(sb, _))

      override private[logging4s] def writePlain(sb: java.lang.StringBuilder, e: Either[A, B]): Unit =
        e.fold(AL.writePlain(sb, _), BL.writePlain(sb, _))

  given LoggableTry: [A] => (L: Loggable[A]) => Loggable[Try[A]] =
    LoggableEither(using anyThrowable, L).contramap(_.toEither)

  given LoggableTuple2: [A, B] => (Loggable[A], Loggable[B], LoggableEncodingConfig) => Loggable[(A, B)] =
    macros.deriveTuple

  given LoggableTuple3: [A, B, C] => (Loggable[A], Loggable[B], Loggable[C], LoggableEncodingConfig) => Loggable[(A, B, C)] =
    macros.deriveTuple

  given LoggableTuple4: [A, B, C, D] => (Loggable[A], Loggable[B], Loggable[C], Loggable[D], LoggableEncodingConfig) => Loggable[(A, B, C, D)] =
    macros.deriveTuple

  given LoggableTuple5: [A, B, C, D, E] => (
      Loggable[A],
      Loggable[B],
      Loggable[C],
      Loggable[D],
      Loggable[E],
      LoggableEncodingConfig,
  ) => Loggable[(A, B, C, D, E)] =
    macros.deriveTuple

  inline given LoggableNamedTuple: [N <: Tuple, V <: Tuple] => LoggableEncodingConfig => Loggable[NamedTuple[N, V]] =
    macros.deriveNamedTuple[N, V]

  given LoggableList: [T] => (L: Loggable[T]) => Loggable[List[T]] =
    ElementsLoggable(L, identity)

  given LoggableVector: [T] => (L: Loggable[T]) => Loggable[Vector[T]] =
    ElementsLoggable(L, identity)

  given LoggableSet: [T] => (L: Loggable[T]) => Loggable[Set[T]] =
    new:
      override val key: ValueKey                 = L.key.pluralized
      override def plain(a: Set[T]): PlainString = PlainString.array(a.toSeq.map(L.plain).sortBy(_.value)*)
      override def json(a: Set[T]): JsonString   = JsonString.array(a.toSeq.map(L.json).sortBy(_.value)*)

  given LoggableArray: [T] => (L: Loggable[T]) => Loggable[Array[T]] =
    ElementsLoggable(L, array => array)

  given LoggableMap: [K, V] => (KL: Loggable[K], VL: Loggable[V], cfg: LoggableEncodingConfig) => Loggable[Map[K, V]] =
    new BufferedLoggable[Map[K, V]]:
      private val entries: Loggable[Map[K, V]] = ElementsLoggable(Loggable[(K, V)], identity)

      override val key: ValueKey = entries.key

      private def objectKey(k: K): String =
        val encoded = KL.json(k).value

        if encoded.length >= 2 && encoded.charAt(0) == '"' && encoded.charAt(encoded.length - 1) == '"'
        then encoded
        else JsonString.quoted(encoded).value

      override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: Map[K, V]): Unit =
        if !cfg.mapAsObject
        then entries.writeJson(sb, a)
        else
          lazy val keys = UniqueNames(suffixed = (quoted, index) => s"${quoted.dropRight(1)}_$index\"")
          val single    = a.sizeIs <= 1
          var first     = true
          sb.append('{'): Unit

          a.foreach { (k, v) =>
            if !first then sb.append(','): Unit
            sb.append(if single then objectKey(k) else keys.settle(objectKey(k))).append(':'): Unit
            VL.writeJson(sb, v)
            first = false
          }

          sb.append('}'): Unit
      end writeJson

      override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: Map[K, V]): Unit =
        if !cfg.mapAsObject
        then entries.writePlain(sb, a)
        else
          val style = cfg.plainValuesStyle
          var first = true
          style.open(sb): Unit

          a.foreach { (k, v) =>
            style.fieldWith(sb, KL.plain(k).value, first)(VL.writePlain(_, v))
            first = false
          }

          style.close(sb): Unit
      end writePlain
  end LoggableMap

private[core] trait LoggableMidPriority extends LoggableLowPriority:

  given LoggableDuration: Loggable[Duration] = new:
    override val key: ValueKey                   = ValueKey("time_ms")
    override def plain(a: Duration): PlainString = PlainString(if a.isFinite then a.toMillis.toString else a.toString)
    override def json(a: Duration): JsonString   = if a.isFinite then JsonString(a.toMillis.toString) else JsonString.Null

  given LoggableZoneId: Loggable[ZoneId] = Loggable.LoggableString.contramap(_.getId, "zone")

  given LoggableSeq: [T] => (L: Loggable[T]) => Loggable[Seq[T]] =
    ElementsLoggable(L, identity)

  given LoggableSome: [T] => (L: Loggable[Option[T]]) => Loggable[Some[T]] = L.contramap(identity)

private[core] trait LoggableLowPriority:

  given LoggableThrowable: [E <: Throwable] => Loggable[E] = Loggable.anyThrowable.asInstanceOf[Loggable[E]]

  given LoggableContainer: [T, C[*]] => (L: Loggable[T], ev: C[T] <:< Iterable[T]) => Loggable[C[T]] =
    container(L, ev)

  @deprecated("kept for binary compatibility, C[T] must now be a subtype of Iterable[T]", "6.1.0")
  def LoggableContainer[T, C[*]](L: Loggable[T], ev: C[T] => Iterable[T]): Loggable[C[T]] =
    container(L, ev)

  private def container[T, C[*]](L: Loggable[T], iterable: C[T] => Iterable[T]): Loggable[C[T]] =
    ElementsLoggable(L, iterable)
