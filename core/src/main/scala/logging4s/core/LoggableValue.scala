package logging4s.core

import logging4s.core.config.{KeyNameStyle, LoggableEncodingConfig, PrettyStyle}

into sealed trait LoggableValue:
  def key: ValueKey
  def plain: PlainString
  def json: JsonString
  def absent: Boolean

  def withKey(updatedKey: ValueKey): LoggableValue

  def pretty(style: PrettyStyle): LoggableValue

  final def pretty: LoggableValue = pretty(PrettyStyle.Json)

  private[core] def prettyStyle: Option[PrettyStyle]

object LoggableValue:

  def apply(key: ValueKey, plain: PlainString, json: JsonString): LoggableValue = Rendered(key, plain, json)

  def deferred[A](key: ValueKey, value: A, loggable: Loggable[A]): LoggableValue = Deferred(key, value, loggable)

  private final case class Rendered(key: ValueKey, plain: PlainString, json: JsonString, prettyStyle: Option[PrettyStyle] = None)
      extends LoggableValue:
    override def absent: Boolean = json == JsonString.Null

    override def withKey(updatedKey: ValueKey): LoggableValue = copy(key = updatedKey)
    override def pretty(style: PrettyStyle): LoggableValue    = copy(prettyStyle = Some(style))

  private final class Deferred[A](val key: ValueKey, value: A, loggable: Loggable[A], val prettyStyle: Option[PrettyStyle] = None)
      extends LoggableValue:
    override lazy val plain: PlainString = RenderFailure.guarded(loggable.plain(value), PlainString(_))
    override lazy val json: JsonString   = RenderFailure.guarded(loggable.json(value), JsonString.quoted)
    override lazy val absent: Boolean    = RenderFailure.guarded(loggable.isAbsent(value), _ => false)

    override def withKey(updatedKey: ValueKey): LoggableValue = Deferred(updatedKey, value, loggable, prettyStyle)
    override def pretty(style: PrettyStyle): LoggableValue    = Deferred(key, value, loggable, Some(style))

  def normalizeKeys(values: Seq[LoggableValue])(using cfg: LoggableEncodingConfig): Seq[LoggableValue] =
    def formatted(value: LoggableValue): String = cfg.keyNameStyle.format(value.key.value)

    if cfg.keyNameStyle == KeyNameStyle.AsIs || !values.exists(value => formatted(value) != value.key.value)
    then values
    else
      values.map { value =>
        val name = formatted(value)
        if name == value.key.value then value else value.withKey(ValueKey(name))
      }

  given [T] => (L: Loggable[T]) => Conversion[T, LoggableValue] = v => deferred(L.key, v, L)

  given [T, C[*]] => (L: Loggable[C[T]]) => Conversion[C[T], LoggableValue] = v => deferred(L.key, v, L)

  private val LinearScanLimit = 8

  private def collides(values: Seq[LoggableValue], reserved: Set[ValueKey]): Boolean =
    if values.isEmpty then false
    else if values.sizeIs == 1 then reserved.contains(values.head.key)
    else if values.sizeIs <= LinearScanLimit then values.exists(value => reserved.contains(value.key) || values.count(_.key == value.key) > 1)
    else
      val seen = scala.collection.mutable.HashSet.empty[ValueKey]
      values.exists(value => reserved.contains(value.key) || !seen.add(value.key))

  def deduplicateKeys(values: Seq[LoggableValue], reserved: Set[ValueKey] = Set.empty): Seq[LoggableValue] =
    if !collides(values, reserved)
    then values
    else
      val unique = UniqueNames(values.iterator.map(_.key.value) ++ reserved.iterator.map(_.value))
      val seen   = scala.collection.mutable.HashSet.from(reserved)

      values.map(value => if seen.add(value.key) then value else value.withKey(ValueKey(unique.suffix(value.key.value))))
  end deduplicateKeys

  def withSource(values: Seq[LoggableValue], position: Position)(using cfg: LoggableEncodingConfig): Seq[LoggableValue] =
    if !cfg.includeSourcePosition
    then values
    else if !values.exists(_.key == Position.Key)
    then values :+ Position.asLogValue(position)
    else
      val key = UniqueNames(values.iterator.map(_.key.value)).suffix(Position.Key.value)
      values :+ Position.asLogValue(position).withKey(ValueKey(key))

  def omitAbsent(values: Seq[LoggableValue]): Seq[LoggableValue] =
    if values.exists(_.absent) then values.filterNot(_.absent) else values

  def mergeByKey(earlier: Seq[LoggableValue], later: Seq[LoggableValue]): Seq[LoggableValue] =
    if earlier.isEmpty then later
    else if later.isEmpty then earlier
    else
      val overridden: ValueKey => Boolean =
        if later.sizeIs <= LinearScanLimit then key => later.exists(_.key == key)
        else later.iterator.map(_.key).toSet

      val kept = if earlier.exists(value => overridden(value.key)) then earlier.filterNot(value => overridden(value.key)) else earlier

      kept ++ later

  def keepLastByKey(values: Seq[LoggableValue]): Seq[LoggableValue] =
    if values.sizeIs <= 1 then values
    else
      val merged = scala.collection.mutable.LinkedHashMap.empty[ValueKey, LoggableValue]

      values.foreach { value =>
        merged.remove(value.key): Unit
        merged.update(value.key, value)
      }

      if merged.size == values.size then values else merged.values.toSeq
