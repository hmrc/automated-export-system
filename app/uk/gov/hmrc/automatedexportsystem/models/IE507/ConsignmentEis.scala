package uk.gov.hmrc.automatedexportsystem.models.IE507

import cats.data.NonEmptyList
import uk.gov.hmrc.automatedexportsystem.xml.RootedXmlWriter.toXmlRoot
import uk.gov.hmrc.automatedexportsystem.xml.XmlWriter.toXml
import uk.gov.hmrc.automatedexportsystem.xml.{XmlRootTag, XmlWriter}

import scala.xml.NodeSeq

final case class ConsignmentEis(
  modeOfTransportAtTheBorder: Option[ModeOfTransportAtTheBorder],
  referenceNumberUCR:         ReferenceNumberUcr,
  parentUcrId:                Option[ParentUcrId],
  transportEquipment:         Option[NonEmptyList[TransportEquipment]],
  locationOfGoods:            LocationOfGoodsEis,
  activeBorderTransportMeans: Option[ActiveBorderTransportMeans],
  transportDocument:          Option[NonEmptyList[TransportDocument]]
)

object ConsignmentEis:
  given consignmentEisTag: XmlRootTag[ConsignmentEis] = XmlRootTag("Consignment")

  given consignmentEisXmlWriter: XmlWriter[ConsignmentEis] =
    (o, label) =>
      val children: NodeSeq =
        o.modeOfTransportAtTheBorder.toXml("modeOfTransportAtTheBorder")
          ++ o.referenceNumberUCR.toXml("referenceNumberUCR")
          ++ o.parentUcrId.toXml("parentUCRID")
          ++ o.transportEquipment.toXmlRoot
          ++ o.locationOfGoods.toXmlRoot
          ++ o.activeBorderTransportMeans.toXmlRoot
          ++ o.transportDocument.toXmlRoot

      XmlWriter.elem(label, children)
