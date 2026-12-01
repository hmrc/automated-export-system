package uk.gov.hmrc.automatedexportsystem.models.IE507

import cats.data.NonEmptyList
import uk.gov.hmrc.automatedexportsystem.xml.RootedXmlWriter.toXmlRoot
import uk.gov.hmrc.automatedexportsystem.xml.{XmlRootTag, XmlWriter}

import scala.xml.NodeSeq

final case class GoodsShipmentEis(consignment: ConsignmentEis, goodsItem: Option[NonEmptyList[GoodsItem]])

object GoodsShipmentEis:
  given goodsShipmentEisTag: XmlRootTag[GoodsShipmentEis] = XmlRootTag("GoodsShipment")

  given goodsShipmentEisXmlWriter: XmlWriter[GoodsShipmentEis] =
    (o, label) =>
      val children: NodeSeq =
        o.consignment.toXmlRoot
          ++ o.goodsItem.toXmlRoot

      XmlWriter.elem(label, children)
