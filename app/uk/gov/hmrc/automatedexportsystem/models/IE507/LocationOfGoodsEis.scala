package uk.gov.hmrc.automatedexportsystem.models.IE507

import uk.gov.hmrc.automatedexportsystem.xml.XmlWriter.toXml
import uk.gov.hmrc.automatedexportsystem.xml.{XmlRootTag, XmlWriter}

import scala.xml.NodeSeq

final case class LocationOfGoodsEis(
  typeOfLocation:            TypeOfLocation,
  qualifierOfIdentification: QualifierOfIdentification,
  authorisationNumber:       Option[AuthorisationNumber],
  additionalIdentifier:      Option[AdditionalIdentifier],
  unLocode:                  Option[UnLocode]
)

object LocationOfGoodsEis:
  given locationOfGoodsEisTag: XmlRootTag[LocationOfGoodsEis] = XmlRootTag("LocationOfGoods")

  given locationOfGoodsEisXmlWriter: XmlWriter[LocationOfGoodsEis] =
    (o, label) =>
      val children: NodeSeq =
        o.typeOfLocation.toXml("typeOfLocation")
          ++ o.qualifierOfIdentification.toXml("qualifierOfIdentification")
          ++ o.authorisationNumber.toXml("authorisationNumber")
          ++ o.additionalIdentifier.toXml("additionalIdentifier")
          ++ o.unLocode.toXml("UNLocode")

      XmlWriter.elem(label, children)
