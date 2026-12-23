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

import ch.qos.logback.classic.Level
import helpers.EitherTFutureOps.{toEitherTLeft, toEitherTRight}
import helpers.LogCapturing
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatest.EitherValues
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.mockito.MockitoSugar
import uk.gov.hmrc.automatedexportsystem.config.AppConfig
import uk.gov.hmrc.automatedexportsystem.connectors.EisConnector
import uk.gov.hmrc.automatedexportsystem.errors.{ConnectorError, EisServiceError}
import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.IE507.eis.*
import uk.gov.hmrc.automatedexportsystem.models.audit.{AesIE507MessageAuditEvent, AesIE507MessageAuditType}
import uk.gov.hmrc.automatedexportsystem.models.codelists.*
import uk.gov.hmrc.automatedexportsystem.models.eis.{EisErrorResponse, EisIE507Request, EisIE507RequestHeaders, SourceFaultDetail}
import uk.gov.hmrc.automatedexportsystem.models.http.HttpHeader
import uk.gov.hmrc.http.HeaderCarrier

import java.time.{Instant, LocalDateTime}
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}

class EisServiceSpec extends AnyFreeSpecLike, Matchers, ScalaFutures, EitherValues, MockitoSugar, LogCapturing:
  object TestData:
    val id:            UUID          = UUID.fromString("6fb33641-6dc7-4a4f-adef-06238c13a317")
    val instant:       Instant       = Instant.parse("2026-08-29T00:00:00.000Z")
    val eoriNumber:    EoriNumber    = EoriNumber("eoriNumber")
    val correlationId: CorrelationId = CorrelationId("correlationId")
    val eisToken:      String        = "token"
    val dateTime:      LocalDateTime = LocalDateTime.parse("2026-08-29T00:00:00")

    val correlationIdHeader: HttpHeader.CorrelationId = HttpHeader.CorrelationId(correlationId.value)
    val authorizationHeader: HttpHeader.Authorization =
      HttpHeader.Authorization(s"Bearer $eisToken")
    val dateHeader: HttpHeader.Date = HttpHeader.Date("date")

    val glc: GoodsLocationCode = GoodsLocationCode("GBAUBELBELGVM")

    val customsOfficeOfExitActual: CustomsOfficeOfExitActual = CustomsOfficeOfExitActual(
      referenceNumber = ReferenceNumber("referenceNumber")
    )

    val glcCodeListEntry: GlcCodeListEntry =
      GlcCodeListEntry(
        GlcLocationCode(TestData.glc.value),
        GlcLocation("glcLocation"),
        GlcDescription("glcDescription"),
        GlcOfficeOfExitName("glcOfficeOfExitName"),
        GlcOfficeOfExit(customsOfficeOfExitActual.referenceNumber.value)
      )

    val typeOfLocation = TypeOfLocation("A")
    val qualifierOfIdentification: QualifierOfIdentification =
      QualifierOfIdentification("U")
    val unLocode: UnLocode = UnLocode("BELBELGVM")

    val glcSplit: (TypeOfLocation, QualifierOfIdentification, UnLocode) =
      (typeOfLocation, qualifierOfIdentification, unLocode)

    val aesIE507Message: AesIE507Message =
      AesIE507Message(
        submissionId = Some(SubmissionId(id)),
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
            locationOfGoods = LocationOfGoods(goodsLocationCode = glc),
            activeBorderTransportMeans = None,
            transportDocument = None
          ),
          goodsItem = None
        )
      )

    val eisIE507Request: EisIE507Request =
      EisIE507Request(
        headers = EisIE507RequestHeaders(
          correlationIdHeader,
          authorizationHeader,
          dateHeader
        ),
        message = EisIE507Message(
          header = EisIE507Header(
            messageSender = MessageSender(eoriNumber.value),
            messageRecipient = MessageRecipient("NECA.XI"),
            preparationDateAndTime = dateTime,
            messageIdentification = MessageIdentification(correlationId.value),
            messageType = MessageType("CC507C")
          ),
          body = EisIE507Body(
            exportOperation = ExportOperation(
              exportOperationType = ExportOperationType.Standard,
              mrn = Mrn("mrn"),
              discrepanciesExist = DiscrepanciesExist(false),
              splitIndicator = SplitIndicator(true)
            ),
            customsOfficeOfExitActual = customsOfficeOfExitActual,
            goodsShipment = GoodsShipmentEis(
              consignment = ConsignmentEis(
                modeOfTransportAtTheBorder = None,
                referenceNumberUCR = ReferenceNumberUcr("referenceNumberUcr"),
                parentUcrId = None,
                transportEquipment = None,
                locationOfGoods = LocationOfGoodsEis(
                  typeOfLocation = typeOfLocation,
                  qualifierOfIdentification = qualifierOfIdentification,
                  authorisationNumber = None,
                  additionalIdentifier = None,
                  unLocode = Some(unLocode)
                ),
                activeBorderTransportMeans = None,
                transportDocument = None
              ),
              goodsItem = None
            )
          )
        )
      )

    val eisErrorResponse: EisErrorResponse =
      EisErrorResponse(
        timestamp = instant,
        correlationId = correlationId.value,
        errorCode = 123,
        errorMessage = "errorMessage",
        source = "source",
        sourceFaultDetail = SourceFaultDetail(Seq.empty)
      )
  end TestData

  given ec: ExecutionContext = ExecutionContext.global

  given hc: HeaderCarrier = HeaderCarrier()

  val eisConnector:       EisConnector       = mock[EisConnector]
  val eisIE507Factory:    EisIE507Factory    = mock[EisIE507Factory]
  val glcCodeListService: GlcCodeListService = mock[GlcCodeListService]
  val auditService:       AuditService       = mock[AuditService]
  val appConfig:          AppConfig          = mock[AppConfig]

  val eisService: EisService =
    EisService(eisConnector, eisIE507Factory, glcCodeListService, auditService, appConfig)

  "EisService" - {

    ".submitMessage" - {

      "when GLC is split successfully" - {

        "should return nothing" - {

          "when EisConnector returns nothing" in {
            when(appConfig.eisToken).thenReturn(TestData.eisToken)

            when(appConfig.auditingEnabled).thenReturn(true)

            when(glcCodeListService.getEntryByCode(GlcLocationCode(TestData.glc.value)))
              .thenReturn(Some(TestData.glcCodeListEntry))

            when(
              eisIE507Factory.request(
                TestData.aesIE507Message,
                TestData.customsOfficeOfExitActual,
                TestData.glcSplit,
                TestData.eoriNumber,
                TestData.authorizationHeader,
                TestData.correlationId
              )
            ).thenReturn(TestData.eisIE507Request)

            when(eisConnector.submitMessage(TestData.eisIE507Request)(using hc))
              .thenReturn(Right(()).toEitherTRight[ConnectorError])

            when(auditService.send(any[AesIE507MessageAuditEvent])(using any[HeaderCarrier]))
              .thenReturn(Future.successful(()))

            withLogCaptureFrom[EisService](Level.DEBUG) { events =>
              val result: Either[EisErrorResponse, Unit] =
                eisService
                  .submitMessage(
                    TestData.aesIE507Message,
                    TestData.eoriNumber,
                    TestData.correlationId
                  )
                  .value
                  .futureValue
                  .value

              result shouldBe Right(())

              val logMessage: String =
                events
                  .find(event => event.getLevel == Level.DEBUG)
                  .map(_.getFormattedMessage)
                  .filter(_.startsWith("Sending"))
                  .getOrElse(fail("Expected DEBUG logging event not found"))

              logMessage shouldBe s"Sending ${AesIE507MessageAuditType.Success.value} audit event"
            }
          }
        }

        "should return an EisErrorResponse" - {

          "when EisConnector returns an EisErrorResponse" in {
            when(appConfig.eisToken).thenReturn(TestData.eisToken)

            when(appConfig.auditingEnabled).thenReturn(true)

            when(glcCodeListService.getEntryByCode(GlcLocationCode(TestData.glc.value)))
              .thenReturn(Some(TestData.glcCodeListEntry))

            when(
              eisIE507Factory.request(
                TestData.aesIE507Message,
                TestData.customsOfficeOfExitActual,
                TestData.glcSplit,
                TestData.eoriNumber,
                TestData.authorizationHeader,
                TestData.correlationId
              )
            ).thenReturn(TestData.eisIE507Request)

            when(eisConnector.submitMessage(TestData.eisIE507Request)(using hc))
              .thenReturn(Left(TestData.eisErrorResponse).toEitherTRight[ConnectorError])

            when(auditService.send(any[AesIE507MessageAuditEvent])(using any[HeaderCarrier]))
              .thenReturn(Future.successful(()))

            withLogCaptureFrom[EisService](Level.DEBUG) { events =>
              val result: Either[EisErrorResponse, Unit] = eisService
                .submitMessage(
                  TestData.aesIE507Message,
                  TestData.eoriNumber,
                  TestData.correlationId
                )
                .value
                .futureValue
                .value

              result shouldBe Left(TestData.eisErrorResponse)

              val logMessage: String =
                events
                  .find(event => event.getLevel == Level.DEBUG)
                  .map(_.getFormattedMessage)
                  .filter(_.startsWith("Sending"))
                  .getOrElse(fail("Expected DEBUG logging event not found"))

              logMessage shouldBe s"Sending ${AesIE507MessageAuditType.Failure.value} audit event"
            }
          }
        }

        "should return an EisServiceError" - {

          "when EisConnector returns a ConnectorError" in {
            when(appConfig.eisToken).thenReturn(TestData.eisToken)

            when(glcCodeListService.getEntryByCode(GlcLocationCode(TestData.glc.value)))
              .thenReturn(Some(TestData.glcCodeListEntry))

            when(
              eisIE507Factory.request(
                TestData.aesIE507Message,
                TestData.customsOfficeOfExitActual,
                TestData.glcSplit,
                TestData.eoriNumber,
                TestData.authorizationHeader,
                TestData.correlationId
              )
            ).thenReturn(TestData.eisIE507Request)

            when(eisConnector.submitMessage(TestData.eisIE507Request)(using hc))
              .thenReturn(
                ConnectorError
                  .UnexpectedError("GET", "/", Exception())
                  .toEitherTLeft[Either[EisErrorResponse, Unit]]
              )

            val eisServiceError: EisServiceError =
              EisServiceError.SubmissionFailedError(
                s"Failed to submit IE507 message to EIS. EORI: ${TestData.eoriNumber.value}, " +
                  s"submissionId: ${TestData.id}"
              )

            val result: EisServiceError = eisService
              .submitMessage(
                TestData.aesIE507Message,
                TestData.eoriNumber,
                TestData.correlationId
              )
              .value
              .futureValue
              .left
              .value

            result shouldBe eisServiceError
          }
        }
      }

      "when GLC is in wrong format" in {
        when(appConfig.eisToken).thenReturn(TestData.eisToken)

        val eisServiceError: EisServiceError = EisServiceError.GlcWrongPattern

        val result: EisServiceError =
          eisService
            .submitMessage(
              TestData.aesIE507Message.copy(
                goodsShipment = TestData.aesIE507Message.goodsShipment.copy(consignment =
                  TestData.aesIE507Message.goodsShipment.consignment.copy(
                    locationOfGoods = LocationOfGoods(goodsLocationCode = GoodsLocationCode("glc"))
                  )
                )
              ),
              TestData.eoriNumber,
              TestData.correlationId
            )
            .value
            .futureValue
            .left
            .value

        result shouldBe eisServiceError
      }
    }
  }
