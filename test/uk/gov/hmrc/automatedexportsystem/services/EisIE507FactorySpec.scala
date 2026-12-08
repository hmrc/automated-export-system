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

package uk.gov.hmrc.automatedexportsystem.services

import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.mockito.MockitoSugar
import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.IE507.eis.{EisIE507Body, EisIE507Header, EisIE507Message}
import uk.gov.hmrc.automatedexportsystem.models.eis.{EisIE507Request, EisIE507RequestHeaders}
import uk.gov.hmrc.automatedexportsystem.models.http.HttpHeader

import java.time.{Clock, Instant, LocalDateTime, ZoneOffset}

class EisIE507FactorySpec extends AnyFreeSpecLike, Matchers, MockitoSugar:
  object TestData:
    val aesIE507Message: AesIE507Message =
      AesIE507Message(
        submissionId = None,
        exportOperation = ExportOperation(
          exportOperationType = ExportOperationType.Standard,
          mrn = Mrn("mrn"),
          discrepanciesExist = DiscrepanciesExist(false),
          splitIndicator = SplitIndicator(true)
        ),
        goodsShipment = GoodsShipment(
          consignment = Consignment(
            modeOfTransportAtTheBorder = None,
            referenceNumberUCR = ReferenceNumberUcr("referenceNumberUcr"),
            parentUcrId = None,
            transportEquipment = None,
            locationOfGoods = LocationOfGoods(goodsLocationCode = GoodsLocationCode("glc")),
            activeBorderTransportMeans = None,
            transportDocument = None
          ),
          goodsItem = None
        )
      )

    val customsOfficeOfExitActual: CustomsOfficeOfExitActual = CustomsOfficeOfExitActual(
      referenceNumber = ReferenceNumber("referenceNumber")
    )

    val typeOfLocation = TypeOfLocation("typeOfLocation")
    val qualifierOfIdentification: QualifierOfIdentification =
      QualifierOfIdentification("qualifierOfIdentification")
    val unLocode: UnLocode = UnLocode("unLocode")

    val glcSplit: (TypeOfLocation, QualifierOfIdentification, UnLocode) =
      (typeOfLocation, qualifierOfIdentification, unLocode)

    val instant:       Instant       = Instant.parse("2026-08-24T00:00:00.000Z")
    val eoriNumber:    EoriNumber    = EoriNumber("eoriNumber")
    val correlationId: CorrelationId = CorrelationId("correlationId")
    val dateTime:      LocalDateTime = LocalDateTime.parse("2026-08-24T00:00:00")

    val authorizationHeader: HttpHeader.Authorization = HttpHeader.Authorization("Bearer token")
    val correlationIdHeader: HttpHeader.CorrelationId = HttpHeader.CorrelationId(correlationId.value)
    val dateHeader:          HttpHeader.Date          = HttpHeader.Date("Mon, 24 Aug 2026 00:00:00 UTC")
  end TestData

  val clock: Clock = Clock.fixed(TestData.instant, ZoneOffset.UTC)

  val eisIE507Factory: EisIE507Factory = EisIE507Factory(clock)

  "EisIE507Factory" - {

    ".request" - {

      "should return an EisIE507Request" - {

        "when correlationId is provided" in {
          val eisIE507Request: EisIE507Request =
            EisIE507Request(
              headers = EisIE507RequestHeaders(
                correlationId = TestData.correlationIdHeader,
                authorization = TestData.authorizationHeader,
                date = TestData.dateHeader
              ),
              message = EisIE507Message(
                header = EisIE507Header(
                  eoriNumber = TestData.eoriNumber,
                  preparationDateAndTime = TestData.dateTime,
                  messageIdentification = MessageIdentification(TestData.correlationId.value)
                ),
                body = EisIE507Body(
                  exportOperation = ExportOperation(
                    exportOperationType = ExportOperationType.Standard,
                    mrn = Mrn("mrn"),
                    discrepanciesExist = DiscrepanciesExist(false),
                    splitIndicator = SplitIndicator(true)
                  ),
                  customsOfficeOfExitActual = CustomsOfficeOfExitActual(
                    referenceNumber = ReferenceNumber("referenceNumber")
                  ),
                  goodsShipment = GoodsShipmentEis(
                    consignment = ConsignmentEis(
                      modeOfTransportAtTheBorder = None,
                      referenceNumberUCR = ReferenceNumberUcr("referenceNumberUcr"),
                      parentUcrId = None,
                      transportEquipment = None,
                      locationOfGoods = LocationOfGoodsEis(
                        typeOfLocation = TypeOfLocation("typeOfLocation"),
                        qualifierOfIdentification = QualifierOfIdentification("qualifierOfIdentification"),
                        authorisationNumber = None,
                        additionalIdentifier = None,
                        unLocode = Some(UnLocode("unLocode"))
                      ),
                      activeBorderTransportMeans = None,
                      transportDocument = None
                    ),
                    goodsItem = None
                  )
                )
              )
            )

          val result: EisIE507Request = eisIE507Factory.request(
            TestData.aesIE507Message,
            TestData.customsOfficeOfExitActual,
            TestData.glcSplit,
            TestData.eoriNumber,
            TestData.authorizationHeader,
            TestData.correlationId
          )

          result shouldBe eisIE507Request
        }

        "when correlationId is not provided (should generate new ones)" in {
          val eisIE507Request: EisIE507Request =
            EisIE507Request(
              headers = EisIE507RequestHeaders(
                correlationId = HttpHeader.CorrelationId("correlationId"),
                authorization = TestData.authorizationHeader,
                date = TestData.dateHeader
              ),
              message = EisIE507Message(
                header = EisIE507Header(
                  eoriNumber = TestData.eoriNumber,
                  preparationDateAndTime = TestData.dateTime,
                  messageIdentification = MessageIdentification(TestData.correlationId.value)
                ),
                body = EisIE507Body(
                  exportOperation = ExportOperation(
                    exportOperationType = ExportOperationType.Standard,
                    mrn = Mrn("mrn"),
                    discrepanciesExist = DiscrepanciesExist(false),
                    splitIndicator = SplitIndicator(true)
                  ),
                  customsOfficeOfExitActual = CustomsOfficeOfExitActual(
                    referenceNumber = ReferenceNumber("referenceNumber")
                  ),
                  goodsShipment = GoodsShipmentEis(
                    consignment = ConsignmentEis(
                      modeOfTransportAtTheBorder = None,
                      referenceNumberUCR = ReferenceNumberUcr("referenceNumberUcr"),
                      parentUcrId = None,
                      transportEquipment = None,
                      locationOfGoods = LocationOfGoodsEis(
                        typeOfLocation = TypeOfLocation("typeOfLocation"),
                        qualifierOfIdentification = QualifierOfIdentification("qualifierOfIdentification"),
                        authorisationNumber = None,
                        additionalIdentifier = None,
                        unLocode = Some(UnLocode("unLocode"))
                      ),
                      activeBorderTransportMeans = None,
                      transportDocument = None
                    ),
                    goodsItem = None
                  )
                )
              )
            )

          val result: EisIE507Request = eisIE507Factory.request(
            TestData.aesIE507Message,
            TestData.customsOfficeOfExitActual,
            TestData.glcSplit,
            TestData.eoriNumber,
            TestData.authorizationHeader,
            TestData.correlationId
          )

          result shouldBe eisIE507Request
        }
      }
    }
  }
