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

import helpers.XmlOps
import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import uk.gov.hmrc.automatedexportsystem.models.codelists.*
import uk.gov.hmrc.automatedexportsystem.xml.RootedXmlWriter.toXmlRoot

import scala.xml.Elem

class GlcCodeListEntrySummaryListSpec extends AnyFreeSpecLike, Matchers:
  object TestData:
    val glcCodeListEntry: GlcCodeListEntry =
      GlcCodeListEntry(
        locationCode = GlcLocationCode("glcLocationCode"),
        location = GlcLocation("glcLocation"),
        description = GlcDescription("glcDescription"),
        officeOfExitName = GlcOfficeOfExitName("glcOfficeOfExitName"),
        officeOfExit = GlcOfficeOfExit("glcOfficeOfExit")
      )

    val glcCodeListEntrySummary1: GlcCodeListEntrySummary =
      GlcCodeListEntrySummary(
        locationCode = GlcLocationCode("glcLocationCode1"),
        description = GlcDescription("glcDescription1")
      )

    val glcCodeListEntrySummary2: GlcCodeListEntrySummary =
      GlcCodeListEntrySummary(
        locationCode = GlcLocationCode("glcLocationCode2"),
        description = GlcDescription("glcDescription2")
      )

    val glcCodeListEntrySummaryList: GlcCodeListEntrySummaryList =
      GlcCodeListEntrySummaryList(List(glcCodeListEntrySummary1, glcCodeListEntrySummary2))

    val glcCodeListEntrySummaryListEmpty: GlcCodeListEntrySummaryList =
      GlcCodeListEntrySummaryList(List.empty)
  end TestData

  "GlcCodeListEntrySummary" - {

    "should be able to be serialized to XML" in {
      val xml: Elem =
        <glc>
          <locationCode>glcLocationCode1</locationCode>
          <description>glcDescription1</description>
        </glc>

      XmlOps.normalize(TestData.glcCodeListEntrySummary1.toXmlRoot) shouldBe XmlOps.normalize(xml)
    }

    ".fromGlcCodeListEntry" - {

      "should map a GlcCodeListEntry to a GlcCodeListEntrySummary" in {
        val glcCodeListEntrySummary: GlcCodeListEntrySummary =
          GlcCodeListEntrySummary(
            locationCode = GlcLocationCode("glcLocationCode"),
            description = GlcDescription("glcDescription")
          )

        GlcCodeListEntrySummary.fromGlcCodeListEntry(TestData.glcCodeListEntry) shouldBe glcCodeListEntrySummary
      }
    }
  }

  "GlcCodeListEntrySummaryList" - {

    "should be able to be serialized to XML" - {

      "when the list contains multiple elements" in {
        val xml: Elem =
          <glcEntries>
            <glc>
              <locationCode>glcLocationCode1</locationCode>
              <description>glcDescription1</description>
            </glc>
            <glc>
              <locationCode>glcLocationCode2</locationCode>
              <description>glcDescription2</description>
            </glc>
          </glcEntries>

        XmlOps.normalize(TestData.glcCodeListEntrySummaryList.toXmlRoot) shouldBe XmlOps.normalize(xml)
      }

      "when the list is empty" in {
        val xml: Elem =
          <glcEntries>
          </glcEntries>
        XmlOps.normalize(TestData.glcCodeListEntrySummaryListEmpty.toXmlRoot) shouldBe XmlOps.normalize(xml)
      }
    }
  }
