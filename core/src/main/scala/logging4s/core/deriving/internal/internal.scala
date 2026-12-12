package logging4s.core.deriving.internal

import scala.annotation.tailrec
import scala.deriving.Mirror

import logging4s.core.*
import logging4s.core.deriving.{FieldPolicy, MaskMode}
import logging4s.core.config.LoggableEncodingConfig

private[internal] def decapitalize(name: String): String =
  if name.isEmpty
  then name
  else s"${name.head.toLower}${name.tail}"

private final case class FieldSpec(loggable: Loggable[Any], key: String, policy: FieldPolicy):
  val quotedKey: String = JsonString.quoted(key).value

  def embedded: Boolean = !policy.hidden && !policy.unembedded

@tailrec
private def unwrapped(loggable: Loggable[?]): Loggable[?] =
  loggable match
    case view: LoggableView[?] => unwrapped(view.origin)
    case other                 => other

private def nestedNames(loggable: Loggable[?]): Option[List[String]] =
  unwrapped(loggable) match
    case product: ProductLoggable[?] => product.fieldNames
    case _                           => None

final class TupleLoggable[T <: Tuple](codecs: => List[Loggable[Any]], cfg: LoggableEncodingConfig) extends Loggable[T]:

  private lazy val loggables: List[Loggable[Any]] = codecs

  private lazy val fieldKeys: List[String] = UniqueNames.of(loggables.map(_.key.value))

  override lazy val key: ValueKey = ValueKey.combine(loggables.map(_.key)*)

  override def plain(t: T): PlainString =
    val elements = t.productIterator
    cfg.plainTupleStyle.render(loggables.map(_.plain(elements.next())))

  override def json(t: T): JsonString =
    val elements = t.productIterator
    if cfg.jsonTupleAsArray
    then JsonString.array(loggables.map(_.json(elements.next()))*)
    else JsonString.obj(fieldKeys.lazyZip(loggables).map((name, l) => name -> l.json(elements.next()))*)

final class ProductLoggable[A](
    typeName: String,
    labels: List[String],
    codecs: => List[Loggable[Any]],
    policies: Map[String, FieldPolicy],
    cfg: LoggableEncodingConfig,
    singleton: Boolean,
) extends Loggable[A]:

  def this(
      typeName: String,
      labels: List[String],
      codecs: => List[Loggable[Any]],
      policies: Map[String, FieldPolicy],
      cfg: LoggableEncodingConfig,
  ) = this(typeName, labels, codecs, policies, cfg, true)

  override val key: ValueKey = ValueKey(decapitalize(typeName))

  private[internal] def fieldless: Boolean = specs.isEmpty

  private[internal] lazy val fieldNames: Option[List[String]] =
    specs.filterNot(_.policy.hidden).foldRight(Option(List.empty[String])) { (spec, names) =>
      if spec.policy.unembedded
      then names.flatMap(rest => nestedNames(spec.loggable).map(_ ::: rest))
      else names.map(spec.key :: _)
    }

  private lazy val specs: List[FieldSpec] =
    val drafts = labels.lazyZip(codecs).map { (label, loggable) =>
      val policy = policies.getOrElse(label, FieldPolicy.none)
      val key    = cfg.keyNameStyle.format(policy.name.getOrElse(label))

      FieldSpec(loggable, key, policy.copy(unembedded = policy.unembedded && policy.mask.isEmpty && !policy.hidden))
    }

    val ownKeys = UniqueNames.of(drafts.filter(_.embedded).map(_.key)).iterator
    val named   = drafts.map(spec => if spec.embedded then spec.copy(key = ownKeys.next()) else spec)
    val claimed = scala.collection.mutable.HashSet.from(named.filter(_.embedded).map(_.key))

    val settled = named.map { spec =>
      if !spec.policy.unembedded
      then spec
      else
        val inner = nestedNames(spec.loggable).getOrElse(Nil)

        if inner.exists(claimed.contains)
        then
          val key = UniqueNames(claimed).settle(spec.key)
          claimed += key
          spec.copy(key = key, policy = spec.policy.copy(unembedded = false))
        else
          claimed ++= inner
          spec
    }

    settled.map { spec =>
      if !spec.policy.unembedded
      then spec
      else
        val inner = nestedNames(spec.loggable).getOrElse(Nil).toSet
        val key   = UniqueNames(claimed.filterNot(inner)).settle(spec.key)
        claimed += key
        spec.copy(key = key)
    }
  end specs

  private lazy val claimedKeys: Set[String] =
    specs
      .filterNot(_.policy.hidden)
      .flatMap(spec => if spec.policy.unembedded then spec.key :: nestedNames(spec.loggable).getOrElse(Nil) else List(spec.key))
      .toSet

  private def visible(spec: FieldSpec, value: Any): Boolean =
    !spec.policy.hidden && !(cfg.omitAbsentValues && RenderFailure.guarded(spec.loggable.isAbsent(value), _ => false))

  private def masked(spec: FieldSpec, mode: MaskMode, value: Any): String =
    mode match
      case MaskMode.Fixed(mask) => mask
      case _                    => RenderFailure.guarded(mode(spec.loggable.plain(value).value), _ => ProductLoggable.Concealed)

  private def fieldJson(spec: FieldSpec, value: Any): String =
    spec.policy.mask match
      case Some(mode) => JsonString.quoted(masked(spec, mode, value)).value
      case None       => RenderFailure.guarded(spec.loggable.json(value), JsonString.quoted).value

  private def fieldPlain(spec: FieldSpec, value: Any): String =
    spec.policy.mask match
      case Some(mode) => masked(spec, mode, value)
      case None       => RenderFailure.guarded(spec.loggable.plain(value), PlainString(_)).value

  override def json(a: A): JsonString =
    if specs.isEmpty && singleton then JsonString.quoted(typeName)
    else if specs.isEmpty then JsonString("{}")
    else
      val fields = a.asInstanceOf[Product].productIterator
      val sb     = new java.lang.StringBuilder(64 + 16 * specs.size).append('{')
      var first  = true

      lazy val extra = scala.collection.mutable.HashSet.empty[String]

      def separate(): Unit =
        if !first then sb.append(','): Unit
        first = false

      def spliceable(spec: FieldSpec, raw: String): Boolean =
        ObjectKeys.isObject(raw) && (nestedNames(spec.loggable).isDefined || {
          val keys = ObjectKeys.of(raw)
          val free = !keys.exists(key => (claimedKeys.contains(key) && key != spec.key) || extra.contains(key))
          if free then extra ++= keys
          free
        })

      specs.foreach { spec =>
        val value = fields.next()

        if visible(spec, value)
        then
          val raw = fieldJson(spec, value)

          if !spec.policy.unembedded || !spliceable(spec, raw)
          then
            separate()
            sb.append(spec.quotedKey).append(':').append(raw): Unit
          else if raw.length > 2
          then
            separate()
            sb.append(raw, 1, raw.length - 1): Unit
      }

      JsonString(sb.append('}').toString)
  end json

  override def plain(a: A): PlainString =
    if specs.isEmpty
    then PlainString(typeName)
    else
      val fields = a.asInstanceOf[Product].productIterator
      val style  = cfg.plainValuesStyle
      val sb     = style.open(new java.lang.StringBuilder(32 * specs.size))
      var first  = true

      specs.foreach { spec =>
        val v = fields.next()
        if visible(spec, v)
        then
          style.field(sb, spec.key, fieldPlain(spec, v), first)
          first = false
      }

      PlainString(style.close(sb).toString)

object ProductLoggable:
  private val Concealed = "***"

final class SumLoggable[A](
    typeName: String,
    labels: List[String],
    codecs: => List[Loggable[Any]],
    mirror: Mirror.SumOf[A],
    cfg: LoggableEncodingConfig,
) extends Loggable[A]:

  private lazy val variants: Vector[Loggable[Any]] = codecs.toVector

  private lazy val tags: Vector[Option[String]] =
    variants.lazyZip(labels).map { (variant, label) =>
      for
        field <- cfg.sumTypeDiscriminator
        names <- nestedNames(variant)
      yield tag(field, names, label)
    }

  private lazy val fieldless: Vector[Boolean] =
    variants.map { variant =>
      unwrapped(variant) match
        case product: ProductLoggable[?] => product.fieldless
        case _                           => false
    }

  private lazy val nested: Vector[Boolean] = variants.map(unwrapped(_).isInstanceOf[SumLoggable[?]])

  private def tag(field: String, names: List[String], label: String): String =
    s"${JsonString.quoted(UniqueNames(names).settle(field)).value}:${JsonString.quoted(label).value}"

  override val key: ValueKey = ValueKey(decapitalize(typeName))

  override def json(a: A): JsonString =
    val ordinal = mirror.ordinal(a)

    cfg.sumTypeDiscriminator match
      case Some(field) if !nested(ordinal) =>
        if fieldless(ordinal)
        then JsonString(s"{${tag(field, Nil, labels(ordinal))}}")
        else tagged(ordinal, field, variants(ordinal).json(a))
      case _                               => variants(ordinal).json(a)

  private def tagged(ordinal: Int, field: String, json: JsonString): JsonString =
    val raw = json.value

    if !ObjectKeys.isObject(raw)
    then json
    else
      val lead = tags(ordinal).getOrElse(tag(field, ObjectKeys.of(raw), labels(ordinal)))
      if raw.length == 2 then JsonString(s"{$lead}") else JsonString(s"{$lead,${raw.substring(1)}")

  override def plain(a: A): PlainString = variants(mirror.ordinal(a)).plain(a)

final class EncodersLoggable[A](typeName: String, enc: JsonEncoder[A], plainEnc: PlainEncoder[A]) extends Loggable[A]:
  override val key: ValueKey            = ValueKey(typeName)
  override def json(a: A): JsonString   = enc.encode(a)
  override def plain(a: A): PlainString = plainEnc.encode(a)
