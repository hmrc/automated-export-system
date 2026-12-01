package uk.gov.hmrc.automatedexportsystem.models.IE507

import play.api.libs.json.{Format, Json}
import uk.gov.hmrc.automatedexportsystem.xml.XmlWriter.toXml
import uk.gov.hmrc.automatedexportsystem.xml.{XmlReader, XmlWriter}

import scala.util.matching.Regex

final case class GoodsLocationCode(value: String) extends AnyVal

object GoodsLocationCode:
  given mongoFormat: Format[GoodsLocationCode] = Json.valueFormat

  given goodsLocationCodeXmlWriter: XmlWriter[GoodsLocationCode] =
    (o, label) => o.value.toXml(label)

  given goodsLocationCodeXmlReader: XmlReader[GoodsLocationCode] =
    XmlReader.stringReader.map(GoodsLocationCode.apply)

  val regex: Regex = "^([a-zA-Z]{2})([a-zA-Z0-9])([a-zA-Z0-9])([a-zA-Z0-9]+)$".r
