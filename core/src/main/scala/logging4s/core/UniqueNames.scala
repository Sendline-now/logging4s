package logging4s.core

import scala.collection.mutable

private[logging4s] final class UniqueNames(
    reserved: IterableOnce[String] = Nil,
    suffixed: (String, Int) => String = (name, index) => s"${name}_$index",
):
  private val taken     = mutable.HashSet.from(reserved)
  private lazy val next = mutable.HashMap.empty[String, Int]

  def settle(name: String): String =
    if taken.add(name) then name else suffix(name)

  def suffix(name: String): String =
    var index     = next.getOrElse(name, 2)
    var candidate = suffixed(name, index)

    while !taken.add(candidate) do
      index += 1
      candidate = suffixed(name, index)

    next.update(name, index + 1)
    candidate

private[logging4s] object UniqueNames:

  def of(names: List[String]): List[String] =
    if names.distinct.sizeIs == names.size
    then names
    else
      val unique = UniqueNames(names)
      val seen   = mutable.HashSet.empty[String]
      names.map(name => if seen.add(name) then name else unique.suffix(name))
