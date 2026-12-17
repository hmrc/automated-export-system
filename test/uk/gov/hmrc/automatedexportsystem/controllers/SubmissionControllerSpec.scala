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

import cats.data.{EitherT, NonEmptyList}
import helpers.EitherTFutureOps.{toEitherTLeft, toEitherTRight}
import helpers.XmlOps
import org.apache.pekko.util.ByteString
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.when
import play.api.mvc.*
import play.api.test.Helpers.writeableOf_AnyContentAsEmpty
import play.api.test.{FakeRequest, Helpers}
import uk.gov.hmrc.automatedexportsystem.controllers.SubmissionController
import uk.gov.hmrc.automatedexportsystem.controllers.actions.*
import uk.gov.hmrc.automatedexportsystem.controllers.actions.request.AesAuthAttr
import uk.gov.hmrc.automatedexportsystem.controllers.parsers.XmlBodyParsers
import uk.gov.hmrc.automatedexportsystem.errors.*
import uk.gov.hmrc.automatedexportsystem.helpers.{AllMocks, BaseSpec}
import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.eis.{EisErrorResponse, SourceFaultDetail}
import uk.gov.hmrc.automatedexportsystem.models.http.{CustomHeaderNames, HttpHeader}
import uk.gov.hmrc.automatedexportsystem.models.mongo.SingleUpdateStatus
import uk.gov.hmrc.automatedexportsystem.models.notification.NotificationEventStatus
import uk.gov.hmrc.automatedexportsystem.models.responses.{Submission, SubmissionSummary, SubmissionSummaryList}
import uk.gov.hmrc.automatedexportsystem.services.{AesIE507XmlValidationService, EisService, SubmissionService}
import uk.gov.hmrc.automatedexportsystem.util.IdGenerator
import uk.gov.hmrc.http.HeaderCarrier

import java.time.{Instant, LocalDateTime}
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}
import scala.xml.{Elem, NodeSeq}

class SubmissionControllerSpec extends BaseSpec, AllMocks:
  object TestData:
    val instant:       Instant       = Instant.parse("2026-08-03T00:00:00Z")
    val id:            UUID          = UUID.fromString("6fb33641-6dc7-4a4f-adef-06238c13a317")
    val submissionId:  SubmissionId  = SubmissionId(id)
    val eoriNumber:    EoriNumber    = EoriNumber("GB123456789000")
    val dateTime:      LocalDateTime = LocalDateTime.parse("2026-08-03T00:00:00")
    val correlationId: CorrelationId = CorrelationId("correlationId")

    val correlationIdHeader: HttpHeader.CorrelationId = HttpHeader.CorrelationId(correlationId.value)

    val submissionSummary1: SubmissionSummary =
      SubmissionSummary(
        submissionId = submissionId,
        mrn = Mrn("mrn1"),
        ducr = ReferenceNumberUcr("referenceNumberUcr1"),
        glc = GoodsLocationCode("glc1"),
        updatedAt = dateTime,
        status = NotificationEventStatus.Awaiting
      )

    val submissionSummary2: SubmissionSummary =
      SubmissionSummary(
        submissionId = submissionId,
        mrn = Mrn("mrn2"),
        ducr = ReferenceNumberUcr("referenceNumberUcr2"),
        glc = GoodsLocationCode("glc2"),
        updatedAt = dateTime,
        status = NotificationEventStatus.Awaiting
      )

    val submissionSummaryList: SubmissionSummaryList =
      SubmissionSummaryList(List(submissionSummary1, submissionSummary2))

    val submissionSummaryListEmpty: SubmissionSummaryList =
      SubmissionSummaryList(Nil)

    val submission: Submission =
      Submission(
        submissionId = submissionId,
        status = NotificationEventStatus.Awaiting,
        exportOperation = ExportOperation(
          exportOperationType = ExportOperationType.Standard,
          mrn = Mrn("mrn"),
          discrepanciesExist = DiscrepanciesExist(true),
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
        ),
        updatedAt = dateTime,
        metadata = None,
        canAmend = false,
        canCancel = false,
        isReadOnly = true
      )

    val aesIE507Message: AesIE507Message =
      AesIE507Message(
        submissionId = None,
        exportOperation = ExportOperation(
          exportOperationType = ExportOperationType.Standard,
          mrn = Mrn("26GB0000X6524786A9"),
          discrepanciesExist = DiscrepanciesExist(false),
          splitIndicator = SplitIndicator(false)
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

    val aesIE507MessageValidXml: Elem =
      <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
        <ExportOperation>
          <type>1</type>
          <MRN>26GB0000X6524786A9</MRN>
          <discrepanciesExist>0</discrepanciesExist>
          <splitIndicator>0</splitIndicator>
        </ExportOperation>
        <GoodsShipment>
          <Consignment>
            <referenceNumberUCR>referenceNumberUcr</referenceNumberUCR>
            <LocationOfGoods>
              <goodsLocationCode>glc</goodsLocationCode>
            </LocationOfGoods>
          </Consignment>
        </GoodsShipment>
      </aes:Submission>

    val aesIE507MessageInvalidXml: Elem =
      <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
        <ExportOperation>
          <type></type>
          <discrepanciesExist>0</discrepanciesExist>
          <splitIndicator>-1</splitIndicator>
        </ExportOperation>
        <GoodsShipment>
          <Consignment>
            <referenceNumberUCR>referenceNumberUcr</referenceNumberUCR>
            <LocationOfGoods>
            </LocationOfGoods>
          </Consignment>
        </GoodsShipment>
      </aes:Submission>

    def eisErrorResponse(status: Int): EisErrorResponse =
      EisErrorResponse(
        timestamp = instant,
        correlationId = correlationId.value,
        errorCode = status,
        errorMessage = "errorMessage",
        source = "source",
        sourceFaultDetail = SourceFaultDetail(
          details = Seq("detail1", "detail2", "detail3")
        )
      )
  end TestData

  trait Setup:
    val controllerComponents: ControllerComponents = Helpers.stubControllerComponents(executionContext = ec)

    val aesXmlPayloadActionRefiner: AesXmlPayloadActionRefiner = AesXmlPayloadActionRefiner()

    val xmlValidationService: AesIE507XmlValidationService = mock[AesIE507XmlValidationService]

    val xmlValidationActionRefiner: XmlValidationActionRefiner[AesIE507XmlValidationService] =
      XmlValidationActionRefiner(xmlValidationService)

    val idGenerator: IdGenerator = mock[IdGenerator]

    when(idGenerator.generateNoHyphen).thenReturn(TestData.correlationId.value)

    val aesIE507ActionRefiner: AesIE507ActionRefiner = AesIE507ActionRefiner()

    val aesAuthAction: AesAuthAction =
      new AesAuthAction(mockAuthConnector, idGenerator)(ec, materializer):
        override def apply[T](next: Action[T]): EssentialAction =
          EssentialAction { rh =>
            next(rh.addAttr(AesAuthAttr.Eori, "GB123456789000"))
          }

    val aesAuthRequestRefiner: AesAuthRequestRefiner = new AesAuthRequestRefiner(idGenerator)

    val xmlBodyParsers: XmlBodyParsers = XmlBodyParsers(controllerComponents.parsers)

    val submissionService: SubmissionService = mock[SubmissionService]

    val eisService: EisService = mock[EisService]

    val submissionController: SubmissionController =
      SubmissionController(
        controllerComponents,
        aesAuthAction,
        aesAuthRequestRefiner,
        aesXmlPayloadActionRefiner,
        xmlValidationActionRefiner,
        aesIE507ActionRefiner,
        xmlBodyParsers,
        submissionService,
        eisService
      )
  end Setup

  "SubmissionController" - {

    ".message" - {

      "should return an Action" - {

        "that returns a 202 Result" - {

          "when applied with a Request containing a valid XML body that passes IE507 request schema validation" - {

            "and the submission is successfully submitted to EIS" in new Setup {
              val request: FakeRequest[NodeSeq] =
                FakeRequest()
                  .withHeaders(CustomHeaderNames.X_CORRELATION_ID -> TestData.correlationId.value)
                  .withBody(TestData.aesIE507MessageValidXml)

              when(xmlValidationService.validate(TestData.aesIE507MessageValidXml))
                .thenReturn(EitherT(Future.successful(Right(()))))

              when(
                submissionService.submitMessage(
                  TestData.aesIE507Message,
                  ExportOperationType.Standard,
                  TestData.eoriNumber,
                  TestData.correlationId
                )
              )
                .thenReturn(SingleUpdateStatus.Upserted("submitUpsert").toEitherTRight[MongoError])

              when(
                eisService.submitMessage(
                  eqTo(TestData.aesIE507Message),
                  EoriNumber(eqTo(TestData.eoriNumber.value)),
                  CorrelationId(eqTo(TestData.correlationId.value))
                )(using any())
              ).thenReturn(Right(()).toEitherTRight[EisServiceError])

              val result: Future[Result] = Helpers.call(submissionController.message, request)

              Helpers.status(result)         shouldBe Helpers.ACCEPTED
              Helpers.contentType(result)    shouldBe None
              Helpers.contentAsBytes(result) shouldBe ByteString.empty
            }
          }
        }

        "that returns a Result with a status code specific to the EisErrorResponse received" - {

          "when applied with a Request containing a valid XML body that passes IE507 request schema validation" - {

            "and EIS returns a EisErrorResponse" - {

              "with a 500 errorCode" in new Setup {
                val request: FakeRequest[NodeSeq] =
                  FakeRequest()
                    .withBody(TestData.aesIE507MessageValidXml)

                when(xmlValidationService.validate(TestData.aesIE507MessageValidXml))
                  .thenReturn(EitherT(Future.successful(Right(()))))

                when(
                  submissionService.submitMessage(
                    TestData.aesIE507Message,
                    ExportOperationType.Standard,
                    TestData.eoriNumber,
                    TestData.correlationId
                  )
                )
                  .thenReturn(SingleUpdateStatus.Upserted("submitUpsert").toEitherTRight[MongoError])

                when(
                  eisService.submitMessage(
                    eqTo(TestData.aesIE507Message),
                    EoriNumber(eqTo(TestData.eoriNumber.value)),
                    CorrelationId(eqTo(TestData.correlationId.value))
                  )(using any())
                ).thenReturn(
                  Left(TestData.eisErrorResponse(Helpers.INTERNAL_SERVER_ERROR))
                    .toEitherTRight[EisService]
                )

                val result: Future[Result] = Helpers.call(submissionController.message, request)

                val eisErrorResponseXml: Elem =
                  <errorDetail xmlns="http://www.hmrc.gsi.gov.uk/eis">
                    <timestamp>{TestData.instant}</timestamp>
                    <correlationId>{TestData.correlationId.value}</correlationId>
                    <errorCode>{Helpers.INTERNAL_SERVER_ERROR}</errorCode>
                    <errorMessage>errorMessage</errorMessage>
                    <source>source</source>
                    <sourceFaultDetail>
                      <detail>detail1</detail>
                      <detail>detail2</detail>
                      <detail>detail3</detail>
                    </sourceFaultDetail>
                  </errorDetail>

                val resultContent: String = Helpers.contentAsString(result)
                val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

                Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
                Helpers.contentType(result) shouldBe Some(Helpers.XML)
                XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(eisErrorResponseXml)
              }

              "with a 400 errorCode" in new Setup {
                val request: FakeRequest[NodeSeq] =
                  FakeRequest()
                    .withBody(TestData.aesIE507MessageValidXml)

                when(xmlValidationService.validate(TestData.aesIE507MessageValidXml))
                  .thenReturn(EitherT(Future.successful(Right(()))))

                when(
                  submissionService.submitMessage(
                    TestData.aesIE507Message,
                    ExportOperationType.Standard,
                    TestData.eoriNumber,
                    TestData.correlationId
                  )
                )
                  .thenReturn(SingleUpdateStatus.Upserted("submitUpsert").toEitherTRight[MongoError])

                when(
                  eisService.submitMessage(
                    eqTo(TestData.aesIE507Message),
                    EoriNumber(eqTo(TestData.eoriNumber.value)),
                    CorrelationId(eqTo(TestData.correlationId.value))
                  )(using any())
                ).thenReturn(
                  Left(TestData.eisErrorResponse(Helpers.BAD_REQUEST))
                    .toEitherTRight[EisService]
                )

                val result: Future[Result] = Helpers.call(submissionController.message, request)

                val eisErrorResponseXml: Elem =
                  <errorDetail xmlns="http://www.hmrc.gsi.gov.uk/eis">
                    <timestamp>{TestData.instant}</timestamp>
                    <correlationId>{TestData.correlationId.value}</correlationId>
                    <errorCode>{Helpers.BAD_REQUEST}</errorCode>
                    <errorMessage>errorMessage</errorMessage>
                    <source>source</source>
                    <sourceFaultDetail>
                      <detail>detail1</detail>
                      <detail>detail2</detail>
                      <detail>detail3</detail>
                    </sourceFaultDetail>
                  </errorDetail>

                val resultContent: String = Helpers.contentAsString(result)
                val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

                Helpers.status(result)      shouldBe Helpers.BAD_REQUEST
                Helpers.contentType(result) shouldBe Some(Helpers.XML)
                XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(eisErrorResponseXml)
              }
            }
          }
        }

        "that returns a 500 Result" - {

          "when applied with a Request containing a valid XML body but XSD schema cannot be found" in new Setup {
            val requestXml: Elem =
              <element>I'm valid XML</element>

            val request: FakeRequest[NodeSeq] =
              FakeRequest()
                .withHeaders("content-type" -> "application/xml")
                .withBody(requestXml)

            val schemaError: SchemaError = SchemaError.SchemaNotFoundError("/schemas/dummy.xsd")

            when(xmlValidationService.validate(requestXml))
              .thenReturn(EitherT(Future.successful(Left(schemaError))))

            val result: Future[Result] = Helpers.call(submissionController.message, request)

            val schemaNotFoundErrorResponseXml: Elem =
              <errorResponse>
                <status>500</status>
                <code>INTERNAL_SERVER_ERROR</code>
                <message>XSD Schema not found: /schemas/dummy.xsd</message>
              </errorResponse>

            val resultContent: String = Helpers.contentAsString(result)
            val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

            Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
            Helpers.contentType(result) shouldBe Some(Helpers.XML)
            XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(schemaNotFoundErrorResponseXml)
          }

          "when applied with a Request containing a valid XML body that passes IE507 request schema validation" - {

            "due to an unexpected error encountered when upserting the submission" in new Setup {
              val request: FakeRequest[NodeSeq] =
                FakeRequest()
                  .withBody(TestData.aesIE507MessageValidXml)

              when(xmlValidationService.validate(TestData.aesIE507MessageValidXml))
                .thenReturn(EitherT(Future.successful(Right(()))))

              val error: SubmissionServiceError = SubmissionServiceError.SubmissionOperationFailure(
                s"Submission update/insert failed. EORI: ${TestData.eoriNumber.value}, " +
                  s"submissionId: ${TestData.submissionId.value.toString}"
              )

              when(
                submissionService.submitMessage(
                  TestData.aesIE507Message,
                  ExportOperationType.Standard,
                  TestData.eoriNumber,
                  TestData.correlationId
                )
              )
                .thenReturn(error.toEitherTLeft[SingleUpdateStatus])

              val result: Future[Result] = Helpers.call(submissionController.message, request)

              val submissionInsertFailureXml: Elem =
                <errorResponse>
                  <status>500</status>
                  <code>INTERNAL_SERVER_ERROR</code>
                  <message>{error.message}</message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionInsertFailureXml)
            }
          }

          "due to an unexpected error encountered when submitting the message to EIS" in new Setup {
            val request: FakeRequest[NodeSeq] =
              FakeRequest()
                .withBody(TestData.aesIE507MessageValidXml)

            when(xmlValidationService.validate(TestData.aesIE507MessageValidXml))
              .thenReturn(EitherT(Future.successful(Right(()))))

            when(
              submissionService.submitMessage(
                TestData.aesIE507Message,
                ExportOperationType.Standard,
                TestData.eoriNumber,
                TestData.correlationId
              )
            )
              .thenReturn(
                SingleUpdateStatus.Upserted("submitUpsert").toEitherTRight[SubmissionServiceError]
              )

            val error: EisServiceError = EisServiceError.SubmissionFailedError(
              s"Failed to submit IE507 message to EIS. EORI: ${TestData.eoriNumber.value}, " +
                s"submissionId: ${TestData.submissionId.value.toString}"
            )

            when(
              eisService.submitMessage(
                eqTo(TestData.aesIE507Message),
                EoriNumber(eqTo(TestData.eoriNumber.value)),
                CorrelationId(eqTo(TestData.correlationId.value))
              )(using any[HeaderCarrier])
            ).thenReturn(error.toEitherTLeft[Either[EisErrorResponse, Unit]])

            val result: Future[Result] = Helpers.call(submissionController.message, request)

            val submissionEisSubmitFailureXml: Elem =
              <errorResponse>
                <status>500</status>
                <code>INTERNAL_SERVER_ERROR</code>
                <message>{error.message}</message>
              </errorResponse>

            val resultContent: String = Helpers.contentAsString(result)
            val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

            Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
            Helpers.contentType(result) shouldBe Some(Helpers.XML)
            XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionEisSubmitFailureXml)
          }
        }

        "that returns a 422 Result" - {

          "when applied with a Request containing a valid XML body but XSD schema cannot be parsed" in new Setup {
            val requestXml: Elem =
              <element>I'm valid XML</element>

            val request: FakeRequest[NodeSeq] =
              FakeRequest()
                .withHeaders("content-type" -> "application/xml")
                .withBody(requestXml)

            val schemaError: SchemaError =
              SchemaError.SchemaParseError(SchemaError.XsdStructureError(1, 1, "Bad parse error"))

            when(xmlValidationService.validate(requestXml))
              .thenReturn(EitherT(Future.successful(Left(schemaError))))

            val result: Future[Result] = Helpers.call(submissionController.message, request)

            val schemaParseErrorResponseXml: Elem =
              <errorResponse>
                <status>422</status>
                <code>UNPROCESSABLE_ENTITY</code>
                <message>XSD Schema could not be parsed</message>
              </errorResponse>

            val resultContent: String = Helpers.contentAsString(result)
            val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

            Helpers.status(result)      shouldBe Helpers.UNPROCESSABLE_ENTITY
            Helpers.contentType(result) shouldBe Some(Helpers.XML)
            XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(schemaParseErrorResponseXml)
          }
        }

        "that returns a 400 Result" - {

          "when applied with a Request containing a valid XML body that doesn't pass IE507 request schema validation" - {

            "due to an XmlSchemaValidationError" in new Setup {
              val requestXml: Elem =
                <element>I'm valid XML</element>

              val request: FakeRequest[NodeSeq] =
                FakeRequest()
                  .withHeaders("content-type" -> "application/xml")
                  .withBody(requestXml)

              val xmlFailedValidationError: XmlFailedValidationError =
                XmlFailedValidationError(
                  NonEmptyList.one(
                    XmlSchemaValidationError(1, 1, "Bad parse error")
                  )
                )

              when(xmlValidationService.validate(requestXml))
                .thenReturn(EitherT(Future.successful(Left(xmlFailedValidationError))))

              val result: Future[Result] = Helpers.call(submissionController.message, request)

              val xmlFailedValidationErrorResponseXml: Elem =
                <errorResponse>
                  <status>400</status>
                  <code>BAD_REQUEST</code>
                  <message>XML failed schema validation</message>
                  <errors>
                    <error>
                      <line>1</line>
                      <column>1</column>
                      <message>Bad parse error</message>
                    </error>
                  </errors>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.BAD_REQUEST
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(xmlFailedValidationErrorResponseXml)
            }

            "due to many XmlSchemaValidationError" in new Setup {
              val requestXml: Elem =
                <element>I'm valid XML</element>

              val request: FakeRequest[NodeSeq] =
                FakeRequest()
                  .withBody(requestXml)

              val xmlFailedValidationError: XmlFailedValidationError =
                XmlFailedValidationError(
                  NonEmptyList.of(
                    XmlSchemaValidationError(1, 1, "Bad parse error 1"),
                    XmlSchemaValidationError(2, 1, "Bad parse error 2"),
                    XmlSchemaValidationError(3, 1, "Bad parse error 3"),
                    XmlSchemaValidationError(4, 1, "Bad parse error 4"),
                    XmlSchemaValidationError(5, 1, "Bad parse error 5")
                  )
                )

              when(xmlValidationService.validate(requestXml))
                .thenReturn(EitherT(Future.successful(Left(xmlFailedValidationError))))

              val result: Future[Result] = Helpers.call(submissionController.message, request)

              val xmlFailedValidationErrorResponseXml: Elem =
                <errorResponse>
                  <status>400</status>
                  <code>BAD_REQUEST</code>
                  <message>XML failed schema validation</message>
                  <errors>
                    <error>
                      <line>1</line>
                      <column>1</column>
                      <message>Bad parse error 1</message>
                    </error>
                    <error>
                      <line>2</line>
                      <column>1</column>
                      <message>Bad parse error 2</message>
                    </error>
                    <error>
                      <line>3</line>
                      <column>1</column>
                      <message>Bad parse error 3</message>
                    </error>
                    <error>
                      <line>4</line>
                      <column>1</column>
                      <message>Bad parse error 4</message>
                    </error>
                    <error>
                      <line>5</line>
                      <column>1</column>
                      <message>Bad parse error 5</message>
                    </error>
                  </errors>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.BAD_REQUEST
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(xmlFailedValidationErrorResponseXml)
            }

            "due to an XmlFailedReadError" in new Setup {
              when(xmlValidationService.validate(TestData.aesIE507MessageInvalidXml))
                .thenReturn(EitherT.rightT[Future, AesError](()))

              val request: FakeRequest[NodeSeq] =
                FakeRequest(Helpers.POST, "/dummy/path")
                  .withHeaders("Content-Type" -> "application/xml")
                  .withBody(TestData.aesIE507MessageInvalidXml)

              val result: Future[Result] = Helpers.call(submissionController.message, request)

              val xmlFailedReadErrorResponseXml: Elem =
                <errorResponse>
                  <status>422</status>
                  <code>UNPROCESSABLE_ENTITY</code>
                  <message>XML failed deserialization</message>
                  <errors>
                    <error>
                      <path>/ExportOperation/type</path>
                      <message>Failed to parse '' to Int</message>
                    </error>
                    <error>
                      <path>/ExportOperation/MRN</path>
                      <message>Element is missing</message>
                    </error>
                    <error>
                      <path>/ExportOperation/splitIndicator</path>
                      <message>Failed to parse '-1' to Boolean</message>
                    </error>
                    <error>
                      <path>/GoodsShipment/Consignment/LocationOfGoods/goodsLocationCode</path>
                      <message>Element is missing</message>
                    </error>
                  </errors>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.UNPROCESSABLE_ENTITY
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(xmlFailedReadErrorResponseXml)
            }
          }
        }
      }
    }

    ".submissions" - {

      "should return an Action" - {

        "when applied with a request that contains a valid EORI" - {

          "that returns a 200 Result with a payload containing all the submissions" - {

            "when there are submissions found with that EORI" in new Setup {
              when(submissionService.getSubmissions(TestData.eoriNumber))
                .thenReturn(EitherT(Future.successful(Right(TestData.submissionSummaryList))))

              val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

              val result: Future[Result] = Helpers.call(submissionController.submissions, request)

              val submissionSummaryListXml: Elem =
                <Submissions>
                  <Submission>
                    <submissionId>{TestData.submissionId.value}</submissionId>
                    <mrn>mrn1</mrn>
                    <ducr>referenceNumberUcr1</ducr>
                    <glc>glc1</glc>
                    <updatedAt>2026-08-03T00:00:00</updatedAt>
                    <status>0</status>
                  </Submission>
                  <Submission>
                    <submissionId>{TestData.submissionId.value}</submissionId>
                    <mrn>mrn2</mrn>
                    <ducr>referenceNumberUcr2</ducr>
                    <glc>glc2</glc>
                    <updatedAt>2026-08-03T00:00:00</updatedAt>
                    <status>0</status>
                  </Submission>
                </Submissions>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.OK
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionSummaryListXml)
            }

            "when there are no submissions found with that EORI" in new Setup {
              when(submissionService.getSubmissions(TestData.eoriNumber))
                .thenReturn(EitherT(Future.successful(Right(TestData.submissionSummaryListEmpty))))

              val request: FakeRequest[AnyContentAsEmpty.type] =
                FakeRequest()

              val result: Future[Result] = Helpers.call(submissionController.submissions, request)

              val submissionSummaryListXml: Elem =
                <Submissions>
                </Submissions>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.OK
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionSummaryListXml)
            }
          }

          "that returns a 500 Result" - {

            "due to an unexpected error encountered while retrieving the submissions" in new Setup {
              when(submissionService.getSubmissions(TestData.eoriNumber))
                .thenReturn(
                  EitherT(
                    Future.successful(
                      Left(
                        SubmissionServiceError.SubmissionOperationFailure(
                          s"Submission retrieval failed for EORI: ${TestData.eoriNumber.value}"
                        )
                      )
                    )
                  )
                )

              val request: FakeRequest[AnyContentAsEmpty.type] =
                FakeRequest()

              val result: Future[Result] = Helpers.call(submissionController.submissions, request)

              val submissionRetrieveFailureXml: Elem =
                <errorResponse>
                  <status>500</status>
                  <code>INTERNAL_SERVER_ERROR</code>
                  <message>
                    Submission retrieval failed for EORI:
                    {TestData.eoriNumber.value}
                  </message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionRetrieveFailureXml)
            }
          }
        }
      }
    }

    ".submission" - {

      "should return an Action" - {

        "when applied with a request that contains a valid EORI" - {

          "that returns a 200 Result with a payload containing a single submission" - {

            "when there is a submission found with that EORI and given submissionId" in new Setup {
              when(submissionService.getSubmission(TestData.eoriNumber, TestData.submissionId))
                .thenReturn(EitherT(Future.successful(Right(TestData.submission))))

              val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

              val result: Future[Result] =
                Helpers.call(submissionController.submission(TestData.submissionId.value), request)

              val submissionXml: Elem =
                <Submission>
                  <submissionId>{TestData.submissionId.value}</submissionId>
                  <status>0</status>
                  <ExportOperation>
                    <type>1</type>
                    <MRN>mrn</MRN>
                    <discrepanciesExist>1</discrepanciesExist>
                    <splitIndicator>1</splitIndicator>
                  </ExportOperation>
                  <GoodsShipment>
                    <Consignment>
                      <referenceNumberUCR>referenceNumberUcr</referenceNumberUCR>
                      <LocationOfGoods>
                        <goodsLocationCode>glc</goodsLocationCode>
                      </LocationOfGoods>
                    </Consignment>
                  </GoodsShipment>
                  <updatedAt>2026-08-03T00:00:00</updatedAt>
                  <canAmend>false</canAmend>
                  <canCancel>false</canCancel>
                  <isReadOnly>true</isReadOnly>
                </Submission>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.OK
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionXml)
            }

          }

          "that returns a 404 Result" - {

            "and there is no submission found with that EORI and given submissionId" in new Setup {
              val submissionServiceErrorMessage: String =
                s"Submission not found for EORI: ${TestData.eoriNumber.value} " +
                  s"and submissionId: ${TestData.submissionId.value}"

              when(submissionService.getSubmission(TestData.eoriNumber, TestData.submissionId))
                .thenReturn(
                  EitherT(
                    Future.successful(
                      Left(
                        SubmissionServiceError.SubmissionNotFound(submissionServiceErrorMessage)
                      )
                    )
                  )
                )

              val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

              val result: Future[Result] =
                Helpers.call(submissionController.submission(TestData.submissionId.value), request)

              val submissionNotFoundXml: Elem =
                <errorResponse>
                  <status>404</status>
                  <code>NOT_FOUND</code>
                  <message>
                    {submissionServiceErrorMessage}
                  </message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.NOT_FOUND
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionNotFoundXml)
            }
          }

          "that returns a 500 Result" - {

            "due to an unexpected error encountered while retrieving the submissions" in new Setup {
              val submissionServiceErrorMessage: String =
                s"Submission retrieval failed for EORI: ${TestData.eoriNumber.value} " +
                  s"and submissionId: ${TestData.submissionId.value}"

              when(submissionService.getSubmission(TestData.eoriNumber, TestData.submissionId))
                .thenReturn(
                  EitherT(
                    Future.successful(
                      Left(
                        SubmissionServiceError.SubmissionOperationFailure(submissionServiceErrorMessage)
                      )
                    )
                  )
                )

              val request: FakeRequest[AnyContentAsEmpty.type] =
                FakeRequest()

              val result: Future[Result] = Helpers.call(submissionController.submission(TestData.submissionId.value), request)

              val submissionRetrieveFailureXml: Elem =
                <errorResponse>
                  <status>500</status>
                  <code>INTERNAL_SERVER_ERROR</code>
                  <message>
                    {submissionServiceErrorMessage}
                  </message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionRetrieveFailureXml)
            }
          }
        }
      }
    }

    ".cancel" - {

      "should return an Action" - {

        "when applied with a request that contains a valid EORI" - {

          "that returns a 204 Result" - {

            "when there is a submission found with that EORI and submissionId" - {

              "and the submission is not cancelled yet" in new Setup {

                when(submissionService.getCancellationMessage(TestData.eoriNumber, TestData.submissionId))
                  .thenReturn(TestData.aesIE507Message.toEitherTRight[SubmissionServiceError])

                when(
                  eisService.submitMessage(
                    eqTo(TestData.aesIE507Message),
                    EoriNumber(eqTo(TestData.eoriNumber.value)),
                    CorrelationId(eqTo(TestData.correlationId.value))
                  )(using any())
                ).thenReturn(Right(()).toEitherTRight[EisServiceError])

                when(submissionService.cancelSubmission(TestData.eoriNumber, TestData.submissionId, TestData.correlationId))
                  .thenReturn(SingleUpdateStatus.Updated("cancel").toEitherTRight[SubmissionServiceError])

                val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

                val result: Future[Result] = Helpers.call(submissionController.cancel(TestData.id), request)

                Helpers.status(result)         shouldBe Helpers.NO_CONTENT
                Helpers.contentType(result)    shouldBe None
                Helpers.contentAsBytes(result) shouldBe ByteString.empty
              }

              "and the submission is already cancelled" in new Setup {
                when(submissionService.cancelSubmission(TestData.eoriNumber, TestData.submissionId, TestData.correlationId))
                  .thenReturn(SingleUpdateStatus.AlreadyUpToDate("cancel").toEitherTRight[SubmissionServiceError])

                when(submissionService.getCancellationMessage(TestData.eoriNumber, TestData.submissionId))
                  .thenReturn(TestData.aesIE507Message.toEitherTRight[SubmissionServiceError])

                when(
                  eisService.submitMessage(
                    eqTo(TestData.aesIE507Message),
                    EoriNumber(eqTo(TestData.eoriNumber.value)),
                    CorrelationId(eqTo(TestData.correlationId.value))
                  )(using any())
                ).thenReturn(Right(()).toEitherTRight[EisServiceError])

                val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

                val result: Future[Result] = Helpers.call(submissionController.cancel(TestData.id), request)

                Helpers.status(result)         shouldBe Helpers.NO_CONTENT
                Helpers.contentType(result)    shouldBe None
                Helpers.contentAsBytes(result) shouldBe ByteString.empty
              }
            }
          }

          "that returns a 404 Result" - {

            "when there is no submission found with that EORI and submissionId" in new Setup {
              val error: SubmissionServiceError = SubmissionServiceError.SubmissionNotFound(
                s"Submission not found. EORI: ${TestData.eoriNumber.value}, submissionId: ${TestData.id}"
              )
              when(submissionService.getCancellationMessage(TestData.eoriNumber, TestData.submissionId))
                .thenReturn(EitherT.leftT[Future, AesIE507Message](error))

              val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

              val result: Future[Result] =
                Helpers.call(submissionController.cancel(TestData.id), request)

              val submissionUpdateFailureXml: Elem =
                <errorResponse>
                  <status>404</status>
                  <code>NOT_FOUND</code>
                  <message>{error.message}</message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.NOT_FOUND
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionUpdateFailureXml)
            }
          }

          "that returns a 500 Result" - {

            "due to an unexpected error encountered while retrieving the submissions" in new Setup {
              val error: SubmissionServiceError = SubmissionServiceError.SubmissionOperationFailure(
                s"Submission update failed. EORI: ${TestData.eoriNumber.value} " +
                  s"and submissionId: ${TestData.submissionId.value}"
              )

              when(submissionService.getCancellationMessage(TestData.eoriNumber, TestData.submissionId))
                .thenReturn(EitherT.leftT[Future, AesIE507Message](error))

              val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

              val result: Future[Result] =
                Helpers.call(submissionController.cancel(TestData.id), request)

              val submissionUpdateFailureXml: Elem =
                <errorResponse>
                  <status>500</status>
                  <code>INTERNAL_SERVER_ERROR</code>
                  <message>{error.message}</message>
                </errorResponse>

              val resultContent: String = Helpers.contentAsString(result)
              val resultXml:     Elem   = XmlOps.loadXmlFromString(resultContent).value

              Helpers.status(result)      shouldBe Helpers.INTERNAL_SERVER_ERROR
              Helpers.contentType(result) shouldBe Some(Helpers.XML)
              XmlOps.normalize(resultXml) shouldBe XmlOps.normalize(submissionUpdateFailureXml)
            }
          }
        }
      }
    }
  }
