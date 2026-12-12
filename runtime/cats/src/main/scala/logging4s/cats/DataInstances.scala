package logging4s.cats

import cats.data.{Chain, Ior, NonEmptyChain, NonEmptyList, NonEmptyMap, NonEmptySeq, NonEmptySet, NonEmptyVector, Validated}

import logging4s.core.config.LoggableEncodingConfig
import logging4s.core.{JsonString, Loggable, PlainString, ValueKey}

trait DataInstances:

  given NonEmptyListLoggable: [T: Loggable] => Loggable[NonEmptyList[T]] =
    Loggable[List[T]].contramap(_.toList)

  given NonEmptyChainLoggable: [T: Loggable] => Loggable[NonEmptyChain[T]] =
    Loggable[List[T]].contramap(_.toChain.toList)

  given NonEmptySeqLoggable: [T: Loggable] => Loggable[NonEmptySeq[T]] =
    Loggable[Seq[T]].contramap(_.toSeq)

  given ValidatedLoggable: [E: Loggable, A: Loggable] => Loggable[Validated[E, A]] =
    Loggable[Either[E, A]].contramap(_.toEither)

  given NonEmptyVectorLoggable: [T: Loggable] => Loggable[NonEmptyVector[T]] =
    Loggable[Vector[T]].contramap(_.toVector)

  given NonEmptySetLoggable: [T: Loggable] => Loggable[NonEmptySet[T]] =
    Loggable[Set[T]].contramap(_.toSortedSet)

  given NonEmptyMapLoggable: [K: Loggable, V: Loggable] => LoggableEncodingConfig => Loggable[NonEmptyMap[K, V]] =
    Loggable[Map[K, V]].contramap(_.toSortedMap)

  given ChainLoggable: [T: Loggable] => Loggable[Chain[T]] =
    Loggable[List[T]].contramap(_.toList)

  given IorLoggable: [A, B] => (AL: Loggable[A], BL: Loggable[B], cfg: LoggableEncodingConfig) => Loggable[Ior[A, B]] =
    new:
      private val both: Loggable[(A, B)] = Loggable[(A, B)]

      override val key: ValueKey =
        ValueKey.combine(AL.key, BL.key)

      override def plain(ior: Ior[A, B]): PlainString =
        ior.fold(AL.plain, BL.plain, (a, b) => both.plain((a, b)))

      override def json(ior: Ior[A, B]): JsonString =
        ior.fold(AL.json, BL.json, (a, b) => both.json((a, b)))
  end IorLoggable

object DataInstances extends DataInstances
