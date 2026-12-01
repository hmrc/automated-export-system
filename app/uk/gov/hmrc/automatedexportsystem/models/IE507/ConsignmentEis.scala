/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
