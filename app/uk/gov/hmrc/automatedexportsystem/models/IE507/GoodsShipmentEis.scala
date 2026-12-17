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
