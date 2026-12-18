package logging4s.benchmarks

import logging4s.core.Loggable

object Codecs:

  val names: List[String] =
    List("derived", "jsoniter", "circe", "zio-json", "play-json", "upickle", "borer", "weepickle", "spray-json", "argonaut", "fabric", "json4s")

  def apply(name: String): Loggable[Order] =
    name match
      case "derived"    => Loggable[Order]
      case "jsoniter"   => JsoniterCodec.loggable
      case "circe"      => CirceCodec.loggable
      case "zio-json"   => ZioJsonCodec.loggable
      case "play-json"  => PlayJsonCodec.loggable
      case "upickle"    => UpickleCodec.loggable
      case "borer"      => BorerCodec.loggable
      case "weepickle"  => WeepickleCodec.loggable
      case "spray-json" => SprayJsonCodec.loggable
      case "argonaut"   => ArgonautCodec.loggable
      case "fabric"     => FabricCodec.loggable
      case "json4s"     => Json4sCodec.loggable
      case other        => throw IllegalArgumentException(s"no codec named $other")

object JsoniterCodec:
  import com.github.plokhotnyuk.jsoniter_scala.core.JsonValueCodec
  import com.github.plokhotnyuk.jsoniter_scala.macros.JsonCodecMaker

  import logging4s.json.jsoniter.JsoniterInstances.given

  given JsonValueCodec[Order] = JsonCodecMaker.make

  val loggable: Loggable[Order] = Loggable.fromEncoders

object CirceCodec:
  import io.circe.Encoder
  import io.circe.generic.semiauto.deriveEncoder

  import logging4s.json.circe.CirceInstances.given

  given Encoder[Address] = deriveEncoder
  given Encoder[Item]    = deriveEncoder
  given Encoder[Order]   = deriveEncoder

  val loggable: Loggable[Order] = Loggable.fromEncoders

object ZioJsonCodec:
  import zio.json.{DeriveJsonEncoder, JsonEncoder}

  import logging4s.json.zio.ZioJsonInstances.given

  given JsonEncoder[Address] = DeriveJsonEncoder.gen
  given JsonEncoder[Item]    = DeriveJsonEncoder.gen
  given JsonEncoder[Order]   = DeriveJsonEncoder.gen

  val loggable: Loggable[Order] = Loggable.fromEncoders

object PlayJsonCodec:
  import play.api.libs.json.{Json, Writes}

  import logging4s.json.play.PlayJsonInstances.given

  given Writes[Address] = Json.writes
  given Writes[Item]    = Json.writes
  given Writes[Order]   = Json.writes

  val loggable: Loggable[Order] = Loggable.fromEncoders

object UpickleCodec:
  import upickle.default.{macroW, Writer}

  import logging4s.json.upickle.UpickleInstances.given

  given Writer[Address] = macroW
  given Writer[Item]    = macroW
  given Writer[Order]   = macroW

  val loggable: Loggable[Order] = Loggable.fromEncoders

object BorerCodec:
  import io.bullet.borer.Encoder
  import io.bullet.borer.NullOptions.given
  import io.bullet.borer.derivation.MapBasedCodecs.deriveEncoder

  import logging4s.json.borer.BorerInstances.given

  given Encoder[Address] = deriveEncoder
  given Encoder[Item]    = deriveEncoder
  given Encoder[Order]   = deriveEncoder

  val loggable: Loggable[Order] = Loggable.fromEncoders

object WeepickleCodec:
  import com.rallyhealth.weepickle.v1.WeePickle.{From, macroFrom}

  import logging4s.json.weepickle.WeepickleInstances.given

  given From[Address] = macroFrom
  given From[Item]    = macroFrom
  given From[Order]   = macroFrom

  val loggable: Loggable[Order] = Loggable.fromEncoders

object SprayJsonCodec:
  import spray.json.RootJsonFormat
  import spray.json.DefaultJsonProtocol.*

  import logging4s.json.spray.SprayJsonInstances.given

  given RootJsonFormat[Address] = jsonFormat4(Address.apply)
  given RootJsonFormat[Item]    = jsonFormat4(Item.apply)
  given RootJsonFormat[Order]   = jsonFormat12(Order.apply)

  val loggable: Loggable[Order] = Loggable.fromEncoders

object ArgonautCodec:
  import argonaut.{Argonaut, EncodeJson}

  import logging4s.json.argonaut.ArgonautInstances.given

  given EncodeJson[Address] =
    Argonaut.jencode4L((address: Address) => (address.street, address.city, address.postalCode, address.country))(
      "street",
      "city",
      "postalCode",
      "country",
    )

  given EncodeJson[Item] =
    Argonaut.jencode4L((item: Item) => (item.sku, item.name, item.quantity, item.priceCents))("sku", "name", "quantity", "priceCents")

  given EncodeJson[Order] =
    Argonaut.jencode12L((order: Order) =>
      (
        order.id,
        order.customerId,
        order.status,
        order.currency,
        order.totalCents,
        order.itemCount,
        order.placedAt,
        order.channel,
        order.giftWrap,
        order.coupon,
        order.address,
        order.items,
      )
    )("id", "customerId", "status", "currency", "totalCents", "itemCount", "placedAt", "channel", "giftWrap", "coupon", "address", "items")

  val loggable: Loggable[Order] = Loggable.fromEncoders

object FabricCodec:
  import fabric.rw.RW
  import fabric.rw.given

  import logging4s.json.fabric.FabricInstances.given

  given RW[Address] = RW.derived
  given RW[Item]    = RW.derived
  given RW[Order]   = RW.derived

  val loggable: Loggable[Order] = Loggable.fromEncoders

object Json4sCodec:
  import org.json4s.{DefaultFormats, Formats}

  import logging4s.json.json4s.Json4sInstances.given

  given Formats = DefaultFormats

  val loggable: Loggable[Order] = Loggable.fromEncoders
