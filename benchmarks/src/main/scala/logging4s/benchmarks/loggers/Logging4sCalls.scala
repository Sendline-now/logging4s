package logging4s.benchmarks.loggers

import logging4s.benchmarks.Order
import logging4s.core.syntax.all.*
import logging4s.core.{LoggableValue, Logging}

final class Logging4sCalls[F[*]](log: Logging[F]):

  private val order     = Order.sample
  private val failure   = Order.failure
  private val requestId = Order.requestId

  def debug(): F[Unit] =
    log.debug(
      "order placed",
      order.id.asLogValue("order_id"),
      order.customerId.asLogValue("customer_id"),
      order.totalCents.asLogValue("total_cents"),
      order.currency.asLogValue("currency"),
      order.itemCount.asLogValue("item_count"),
    )

  def info(): F[Unit] = placed(log)

  def error(): F[Unit] =
    log.error(
      "payment failed",
      failure,
      order.id.asLogValue("order_id"),
      order.customerId.asLogValue("customer_id"),
      order.totalCents.asLogValue("total_cents"),
      order.currency.asLogValue("currency"),
      order.itemCount.asLogValue("item_count"),
    )

  def placed(on: Logging[F]): F[Unit] =
    on.info(
      "order placed",
      order.id.asLogValue("order_id"),
      order.customerId.asLogValue("customer_id"),
      order.totalCents.asLogValue("total_cents"),
      order.currency.asLogValue("currency"),
      order.itemCount.asLogValue("item_count"),
    )

  def requestScope(): LoggableValue = requestId.asLogValue("request_id")
