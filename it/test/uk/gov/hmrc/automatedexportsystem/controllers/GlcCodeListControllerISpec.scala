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

package uk.gov.hmrc.automatedexportsystem.controllers

import cats.data.NonEmptyList
import com.google.inject.{AbstractModule, TypeLiteral}
import helpers.EitherTFutureOps.toEitherTRight
import helpers.XmlOps
import org.mockito.Mockito.when
import play.api.inject.guice.GuiceableModule
import play.api.mvc.{AnyContentAsEmpty, Result}
import play.api.test.Helpers.writeableOf_AnyContentAsEmpty
import play.api.test.{FakeRequest, Helpers}
import uk.gov.hmrc.automatedexportsystem.csv.CsvResource
import uk.gov.hmrc.automatedexportsystem.helpers.BaseISpec
import uk.gov.hmrc.automatedexportsystem.models.codelists.*
import uk.gov.hmrc.automatedexportsystem.services.CsvLoader

import scala.concurrent.Future
import scala.xml.Elem

class GlcCodeListControllerISpec extends BaseISpec:
  object TestData:
    val glcCodeListEntry1: GlcCodeListEntry =
      GlcCodeListEntry(
        locationCode = GlcLocationCode("glcLocationCode1"),
        location = GlcLocation("glcLocation1"),
        description = GlcDescription("glcDescription1"),
        officeOfExitName = GlcOfficeOfExitName("glcOfficeOfExitName1"),
        officeOfExit = GlcOfficeOfExit("glcOfficeOfExit1")
      )

    val glcCodeListEntry2: GlcCodeListEntry =
      GlcCodeListEntry(
        locationCode = GlcLocationCode("glcLocationCode2"),
        location = GlcLocation("glcLocation2"),
        description = GlcDescription("glcDescription2"),
        officeOfExitName = GlcOfficeOfExitName("glcOfficeOfExitName2"),
        officeOfExit = GlcOfficeOfExit("glcOfficeOfExit2")
      )

    val glcListEndpoint: String = "/automated-export-system/codelist/glc"
  end TestData

  val glcCodeListLoader: CsvLoader.GlcCodeListLoader = mock

  when(glcCodeListLoader.load(CsvResource.GlcCodeList))
    .thenReturn(
      NonEmptyList
        .of(
          TestData.glcCodeListEntry1,
          TestData.glcCodeListEntry2
        )
        .toEitherTRight
    )

  override def bindingOverrides: Seq[GuiceableModule] =
    super.bindingOverrides ++ Seq(
      new AbstractModule {
        override def configure(): Unit =
          bind(new TypeLiteral[CsvLoader.GlcCodeListLoader]() {}).toInstance(glcCodeListLoader)
      }
    )

  "GlcCodeListController" - {

    "should handle an incoming GET request to the /codelist/glc endpoint" - {

      "and return a 200 Response with a payload containing all GLC code list entries" in {
        val request: FakeRequest[AnyContentAsEmpty.type] =
          FakeRequest(Helpers.GET, TestData.glcListEndpoint)

        val glcCodeListEntrySummaryListXml: Elem =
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

        val result:        Future[Result] = Helpers.route(app, request).value
        val resultContent: String         = Helpers.contentAsString(result)
        val resultXml:     Elem           = XmlOps.loadXmlFromString(resultContent).value

        Helpers.status(result)      shouldBe Helpers.OK
        Helpers.contentType(result) shouldBe Some(Helpers.XML)
        XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(glcCodeListEntrySummaryListXml)
      }
    }
  }
