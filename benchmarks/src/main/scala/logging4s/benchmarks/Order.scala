package logging4s.benchmarks

import logging4s.core.Loggable

final case class Address(street: String, city: String, postalCode: String, country: String) derives Loggable

final case class Item(sku: String, name: String, quantity: Int, priceCents: Long) derives Loggable

final case class Order(
    id: Long,
    customerId: String,
    status: String,
    currency: String,
    totalCents: Long,
    itemCount: Int,
    placedAt: String,
    channel: String,
    giftWrap: Boolean,
    coupon: Option[String],
    address: Address,
    items: List[Item],
) derives Loggable

object Order:

  val sample: Order = Order(
    id = 1048576L,
    customerId = "c-7f3a9e21",
    status = "paid",
    currency = "EUR",
    totalCents = 12497L,
    itemCount = 3,
    placedAt = "2026-12-18T09:41:07.512Z",
    channel = "web",
    giftWrap = false,
    coupon = Some("WINTER10"),
    address = Address("Keizersgracht 123", "Amsterdam", "1015 CJ", "NL"),
    items = List(
      Item("sku-1001", "Wool scarf", 1, 3999L),
      Item("sku-2002", "Leather gloves", 1, 5499L),
      Item("sku-3003", "Thermal socks", 2, 1499L),
    ),
  )

  val requestId: String = "req-5d1c0b7e"

  val failure: IllegalStateException = Payments.charge()

object Payments:

  def charge(): IllegalStateException = authorize(3)

  private def authorize(attempts: Int): IllegalStateException =
    if attempts == 0
    then IllegalStateException("card declined by the issuer")
    else authorize(attempts - 1)
