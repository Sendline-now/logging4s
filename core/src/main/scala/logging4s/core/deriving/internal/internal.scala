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

final class TupleLoggable[T <: Tuple](codecs: => List[Loggable[Any]], cfg: LoggableEncodingConfig) extends BufferedLoggable[T]:

  private lazy val loggables: List[Loggable[Any]] = codecs

  private lazy val quotedKeys: List[String] = UniqueNames.of(loggables.map(_.key.value)).map(JsonString.quoted(_).value)

  override lazy val key: ValueKey = ValueKey.combine(loggables.map(_.key)*)

  override def json(t: T): JsonString   = super.json(t)
  override def plain(t: T): PlainString = super.plain(t)

  override private[logging4s] def writePlain(sb: java.lang.StringBuilder, t: T): Unit =
    sb.append(cfg.plainTupleStyle.opening): Unit

    loggables.zipWithIndex.foreach { (loggable, index) =>
      if index > 0 then sb.append(", "): Unit
      loggable.writePlain(sb, t.productElement(index))
    }

    sb.append(cfg.plainTupleStyle.closing): Unit

  override private[logging4s] def writeJson(sb: java.lang.StringBuilder, t: T): Unit =
    sb.append(if cfg.jsonTupleAsArray then '[' else '{'): Unit

    loggables.lazyZip(quotedKeys).zipWithIndex.foreach { case ((loggable, quotedKey), index) =>
      if index > 0 then sb.append(','): Unit
      if !cfg.jsonTupleAsArray then sb.append(quotedKey).append(':'): Unit
      loggable.writeJson(sb, t.productElement(index))
    }

    sb.append(if cfg.jsonTupleAsArray then ']' else '}'): Unit

final class ProductLoggable[A](
    typeName: String,
    labels: List[String],
    codecs: => List[Loggable[Any]],
    policies: Map[String, FieldPolicy],
    cfg: LoggableEncodingConfig,
    singleton: Boolean,
) extends BufferedLoggable[A]:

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

  private def writeJsonField(sb: java.lang.StringBuilder, spec: FieldSpec, value: Any): Unit =
    spec.policy.mask match
      case Some(mode) => JsonString.appendQuoted(sb, masked(spec, mode, value)): Unit
      case None       => RenderFailure.rolledBack(sb)(spec.loggable.writeJson(sb, value), JsonString.appendQuoted(sb, _): Unit)

  private def writePlainField(sb: java.lang.StringBuilder, spec: FieldSpec, value: Any): Unit =
    spec.policy.mask match
      case Some(mode) => sb.append(masked(spec, mode, value)): Unit
      case None       => RenderFailure.rolledBack(sb)(spec.loggable.writePlain(sb, value), sb.append(_): Unit)

  private def splicedKeys(spec: FieldSpec, raw: String, earlier: Set[String]): Option[List[String]] =
    if !ObjectKeys.isObject(raw)
    then None
    else if nestedNames(spec.loggable).isDefined
    then Some(Nil)
    else Some(ObjectKeys.of(raw)).filterNot(_.exists(key => (claimedKeys.contains(key) && key != spec.key) || earlier.contains(key)))

  override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit =
    if specs.isEmpty && singleton then JsonString.appendQuoted(sb, typeName): Unit
    else if specs.isEmpty then sb.append("{}"): Unit
    else
      val product = a.asInstanceOf[Product]
      var spliced = Set.empty[String]
      var rest    = specs
      var index   = 0
      var first   = true

      def entry(spec: FieldSpec): java.lang.StringBuilder =
        if !first then sb.append(','): Unit
        first = false
        sb.append(spec.quotedKey).append(':')

      sb.append('{'): Unit

      while rest.nonEmpty do
        val spec  = rest.head
        val value = product.productElement(index)

        if visible(spec, value)
        then
          if !spec.policy.unembedded
          then
            entry(spec): Unit
            writeJsonField(sb, spec, value)
          else
            val raw = RenderFailure.guarded(spec.loggable.json(value), JsonString.quoted).value

            splicedKeys(spec, raw, spliced) match
              case None       => entry(spec).append(raw): Unit
              case Some(keys) =>
                spliced ++= keys
                if raw.length > 2
                then
                  if !first then sb.append(','): Unit
                  first = false
                  sb.append(raw, 1, raw.length - 1): Unit

        rest = rest.tail
        index += 1
      end while

      sb.append('}'): Unit
  end writeJson

  override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit =
    if specs.isEmpty
    then sb.append(typeName): Unit
    else
      val product = a.asInstanceOf[Product]
      val style   = cfg.plainValuesStyle
      var rest    = specs
      var index   = 0
      var first   = true

      style.open(sb): Unit

      while rest.nonEmpty do
        val spec  = rest.head
        val value = product.productElement(index)

        if visible(spec, value)
        then
          style.fieldWith(sb, spec.key, first)(writePlainField(_, spec, value))
          first = false

        rest = rest.tail
        index += 1
      end while

      style.close(sb): Unit
  end writePlain

object ProductLoggable:
  private val Concealed = "***"

final class SumLoggable[A](
    typeName: String,
    labels: List[String],
    codecs: => List[Loggable[Any]],
    mirror: Mirror.SumOf[A],
    cfg: LoggableEncodingConfig,
) extends BufferedLoggable[A]:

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

  override private[logging4s] def writeJson(sb: java.lang.StringBuilder, a: A): Unit =
    val ordinal = mirror.ordinal(a)
    val start   = sb.length

    if !fieldless(ordinal) || cfg.sumTypeDiscriminator.isEmpty
    then variants(ordinal).writeJson(sb, a)
    else sb.append("{}"): Unit

    cfg.sumTypeDiscriminator.filterNot(_ => nested(ordinal)).foreach(field => writeTag(sb, start, field, ordinal))

  private def writeTag(sb: java.lang.StringBuilder, start: Int, field: String, ordinal: Int): Unit =
    val length = sb.length - start

    if length >= 2 && sb.charAt(start) == '{' && sb.charAt(sb.length - 1) == '}'
    then
      val lead = tags(ordinal).getOrElse(tag(field, ObjectKeys.of(sb.substring(start)), labels(ordinal)))
      sb.insert(start + 1, if length == 2 then lead else s"$lead,"): Unit

  override private[logging4s] def writePlain(sb: java.lang.StringBuilder, a: A): Unit =
    variants(mirror.ordinal(a)).writePlain(sb, a)

final class EncodersLoggable[A](typeName: String, enc: JsonEncoder[A], plainEnc: PlainEncoder[A]) extends Loggable[A]:
  override val key: ValueKey            = ValueKey(typeName)
  override def json(a: A): JsonString   = enc.encode(a)
  override def plain(a: A): PlainString = plainEnc.encode(a)
