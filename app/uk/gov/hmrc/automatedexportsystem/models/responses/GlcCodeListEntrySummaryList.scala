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

package uk.gov.hmrc.automatedexportsystem.models.responses

import uk.gov.hmrc.automatedexportsystem.models.codelists.{GlcCodeListEntry, GlcDescription, GlcLocationCode}
import uk.gov.hmrc.automatedexportsystem.xml.RootedXmlWriter.toXmlRoot
import uk.gov.hmrc.automatedexportsystem.xml.XmlWriter.toXml
import uk.gov.hmrc.automatedexportsystem.xml.{XmlRootTag, XmlWriter}

import scala.xml.NodeSeq

final case class GlcCodeListEntrySummaryList(entries: List[GlcCodeListEntrySummary])

object GlcCodeListEntrySummaryList:
  given glcCodeListEntrySummaryListTag: XmlRootTag[GlcCodeListEntrySummaryList] =
    XmlRootTag("glcEntries")

  given glcCodeListEntrySummaryListXmlWriter: XmlWriter[GlcCodeListEntrySummaryList] =
    (o, label) => XmlWriter.elem(label, o.entries.toXmlRoot)

final case class GlcCodeListEntrySummary(
  locationCode: GlcLocationCode,
  description:  GlcDescription
)

object GlcCodeListEntrySummary:
  given glcCodeListEntrySummaryTag: XmlRootTag[GlcCodeListEntrySummary] = XmlRootTag("glc")

  given glcCodeListEntrySummaryXmlWriter: XmlWriter[GlcCodeListEntrySummary] =
    given XmlWriter[GlcLocationCode] with
      def write(o: GlcLocationCode, label: String): NodeSeq =
        o.value.toXml(label)

    given XmlWriter[GlcDescription] with
      def write(o: GlcDescription, label: String): NodeSeq =
        o.value.toXml(label)

    (o, label) =>
      val children: NodeSeq =
        o.locationCode.toXml("locationCode")
          ++ o.description.toXml("description")

      XmlWriter.elem(label, children)
  end glcCodeListEntrySummaryXmlWriter

  def fromGlcCodeListEntry(entry: GlcCodeListEntry): GlcCodeListEntrySummary =
    GlcCodeListEntrySummary(
      entry.locationCode,
      entry.description
    )
end GlcCodeListEntrySummary
