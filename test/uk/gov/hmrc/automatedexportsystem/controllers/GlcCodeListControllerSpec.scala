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
import helpers.EitherTFutureOps.{toEitherTLeft, toEitherTRight}
import helpers.XmlOps
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.stream.Materializer
import org.mockito.Mockito.when
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import org.scalatest.{BeforeAndAfterAll, EitherValues}
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.{AnyContentAsEmpty, ControllerComponents, Result}
import play.api.test.Helpers.writeableOf_AnyContentAsEmpty
import play.api.test.{DefaultAwaitTimeout, FakeRequest, Helpers}
import uk.gov.hmrc.automatedexportsystem.config.AppConfig
import uk.gov.hmrc.automatedexportsystem.csv.CsvResource
import uk.gov.hmrc.automatedexportsystem.errors.{CsvLoaderError, CsvMapperError}
import uk.gov.hmrc.automatedexportsystem.models.codelists.*
import uk.gov.hmrc.automatedexportsystem.services.{CsvLoader, GlcCodeListService}

import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContext, Future}
import scala.xml.Elem

class GlcCodeListControllerSpec extends AnyFreeSpecLike, Matchers, EitherValues, ScalaFutures, DefaultAwaitTimeout, MockitoSugar, BeforeAndAfterAll:
  override given patienceConfig: PatienceConfig = PatienceConfig(1500.millis, 15.millis)

  val actorSystem: ActorSystem = ActorSystem("GlcCodeListControllerSpe")

  given mat: Materializer = Materializer(actorSystem)

  override def afterAll(): Unit =
    actorSystem.terminate().futureValue
    super.afterAll()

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
  end TestData

  trait Setup:
    given ec: ExecutionContext = ExecutionContext.global

    val controllerComponents: ControllerComponents =
      Helpers.stubControllerComponents(executionContext = ec)

    val appConfig: AppConfig = mock

    when(appConfig.csvLoaderStartupLoadTimeInSecondsGlcCodeList)
      .thenReturn(1.second)

    val glcCodeListLoader: CsvLoader.GlcCodeListLoader = mock

    lazy val glcCodeListService: GlcCodeListService =
      GlcCodeListService(glcCodeListLoader, appConfig)

    lazy val glcCodeListController: GlcCodeListController =
      GlcCodeListController(controllerComponents, glcCodeListService)
  end Setup

  "GlcCodeListController" - {

    ".glcList" - {

      "should return an Action" - {

        "that returns a 200 Result with a payload containing all GLC code list entries" in new Setup {
          when(glcCodeListLoader.load(CsvResource.GlcCodeList))
            .thenReturn(
              NonEmptyList
                .of(
                  TestData.glcCodeListEntry1,
                  TestData.glcCodeListEntry2
                )
                .toEitherTRight
            )

          val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

          val result: Future[Result] = Helpers.call(glcCodeListController.glcList, request)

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

          val resultContent: String = Helpers.contentAsString(result)
          val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

          Helpers.status(result)      shouldBe Helpers.OK
          Helpers.contentType(result) shouldBe Some(Helpers.XML)
          XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(glcCodeListEntrySummaryListXml)
        }
      }

      "should throw an exception if GlcCodeListService fails to initialize" in new Setup {
        when(glcCodeListLoader.load(CsvResource.GlcCodeList))
          .thenReturn(
            NonEmptyList
              .of(
                CsvLoaderError.MappingFailed(
                  0,
                  "expectedType",
                  NonEmptyList.one(
                    CsvMapperError.MissingColumn("missingColumn")
                  )
                )
              )
              .toEitherTLeft
          )

        val exception: RuntimeException = intercept(glcCodeListController.glcList)

        exception.getMessage          shouldBe "GlcCodeListService failed to initialize"
        exception.getCause.getMessage shouldBe "CsvLoader failed to load GLC code list. " +
          "errors=[MappingFailed(0,expectedType,NonEmptyList(MissingColumn(missingColumn)))]"
      }
    }
  }
