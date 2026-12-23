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

import cats.data.EitherT
import play.api.Logging
import uk.gov.hmrc.automatedexportsystem.config.AppConfig
import uk.gov.hmrc.automatedexportsystem.connectors.EisConnector
import uk.gov.hmrc.automatedexportsystem.errors.EisServiceError
import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.audit.AesIE507MessageAuditEvent
import uk.gov.hmrc.automatedexportsystem.models.codelists.GlcLocationCode
import uk.gov.hmrc.automatedexportsystem.models.eis.{EisErrorResponse, EisIE507Request}
import uk.gov.hmrc.automatedexportsystem.models.http.HttpHeader
import uk.gov.hmrc.http.HeaderCarrier

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class EisService @Inject() (
  eisConnector:       EisConnector,
  eisIE507Factory:    EisIE507Factory,
  glcCodeListService: GlcCodeListService,
  auditService:       AuditService,
  appConfig:          AppConfig
)(using protected val ec: ExecutionContext)
    extends Logging:
  def submitMessage(
    aesIE507Message: AesIE507Message,
    eoriNumber:      EoriNumber,
    correlationId:   CorrelationId
  )(using hc: HeaderCarrier): EitherT[Future, EisServiceError, Either[EisErrorResponse, Unit]] =
    val eisToken: String = appConfig.eisToken

    val authorization: HttpHeader.Authorization =
      HttpHeader.Authorization(s"Bearer $eisToken")

    val glc: GoodsLocationCode = aesIE507Message.goodsShipment.consignment.locationOfGoods.goodsLocationCode

    val eisIE507Request: EitherT[Future, EisServiceError, EisIE507Request] =
      EitherT.fromEither[Future](
        splitGlc(glc)
          .map(glcSplit =>
            eisIE507Factory.request(
              aesIE507Message,
              getCustomsOfficeOfExitActual(glc),
              glcSplit,
              eoriNumber,
              authorization,
              correlationId
            )
          )
      )

    eisIE507Request
      .flatMap(request =>
        eisConnector
          .submitMessage(request)
          .semiflatTap {
            case Right(_) =>
              sendAesIE507MessageAuditEvent(
                AesIE507MessageAuditEvent.success(
                  correlationId,
                  aesIE507Message
                )
              )
            case Left(eisErrorResponse) =>
              sendAesIE507MessageAuditEvent(
                AesIE507MessageAuditEvent.failure(
                  correlationId,
                  aesIE507Message,
                  eisErrorResponse
                )
              )
          }
          .leftMap(_ =>
            EisServiceError.SubmissionFailedError(
              s"Failed to submit IE507 message to EIS. " +
                s"${getContext(eoriNumber, aesIE507Message.submissionId)}"
            )
          )
      )
  end submitMessage

  private def getContext(eoriNumber: EoriNumber, submissionId: Option[SubmissionId]): String =
    Seq(
      Some(s"EORI: ${eoriNumber.value}"),
      submissionId.map(submissionId => s"submissionId: ${submissionId.value}")
    ).flatten.mkString(", ")

  private def sendAesIE507MessageAuditEvent(auditEvent: AesIE507MessageAuditEvent)(using HeaderCarrier): Future[Unit] =
    if appConfig.auditingEnabled then
      logger.debug(s"Sending ${auditEvent.auditType.value} audit event")

      auditService.send(auditEvent)
    else Future.successful(logger.debug(s"Auditing disabled"))

  private def splitGlc(
    glc: GoodsLocationCode
  ): Either[EisServiceError, (TypeOfLocation, QualifierOfIdentification, UnLocode)] =
    glc.value match
      case GoodsLocationCode.regex(_, typeOfLocation, qualifierOfIdentification, unLocode) =>
        Right(
          (
            TypeOfLocation(typeOfLocation),
            QualifierOfIdentification(qualifierOfIdentification),
            UnLocode(unLocode)
          )
        )
      case _ => Left(EisServiceError.GlcWrongPattern)

  private def getCustomsOfficeOfExitActual(glc: GoodsLocationCode): CustomsOfficeOfExitActual =
    glcCodeListService
      .getEntryByCode(GlcLocationCode(glc.value))
      .map(entry => CustomsOfficeOfExitActual(ReferenceNumber(entry.officeOfExit.value)))
      .getOrElse(
        CustomsOfficeOfExitActual.BelfastMaritime
      ) // TODO AES-1256-1257: what do we do here? return error or keep default value like currently?
end EisService
