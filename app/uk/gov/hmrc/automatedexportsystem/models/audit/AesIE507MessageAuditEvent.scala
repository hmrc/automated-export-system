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

package uk.gov.hmrc.automatedexportsystem.models.audit

import play.api.libs.json.{Json, OWrites}
import uk.gov.hmrc.automatedexportsystem.errors.ResponseCode
import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.eis.EisErrorResponse

final case class AesIE507MessageAuditEvent private (
  correlationId:   CorrelationId,
  submissionId:    Option[SubmissionId],
  exportOperation: ExportOperation,
  goodsShipment:   GoodsShipment,
  response:        AesIE507MessageAuditEvent.Response
) extends AuditEvent[AesIE507MessageAuditEvent]:
  def auditType: AesIE507MessageAuditType =
    if response.outcomeSuccessful then AesIE507MessageAuditType.Success
    else AesIE507MessageAuditType.Failure

object AesIE507MessageAuditEvent:
  final case class Response(
    outcomeSuccessful: Boolean,
    responseCode:      Int,
    error:             Option[String]
  )

  private object Response:
    given oWrites: OWrites[Response] = Json.writes

  given oWrites: OWrites[AesIE507MessageAuditEvent] = Json.writes

  def success(
    correlationId:   CorrelationId,
    aesIE507Message: AesIE507Message
  ): AesIE507MessageAuditEvent =
    AesIE507MessageAuditEvent(
      correlationId,
      aesIE507Message.submissionId,
      aesIE507Message.exportOperation,
      aesIE507Message.goodsShipment,
      Response(
        outcomeSuccessful = true,
        responseCode = ResponseCode.NoContent.status,
        error = None
      )
    )

  def failure(
    correlationId:    CorrelationId,
    aesIE507Message:  AesIE507Message,
    eisErrorResponse: EisErrorResponse
  ): AesIE507MessageAuditEvent =
    AesIE507MessageAuditEvent(
      correlationId,
      aesIE507Message.submissionId,
      aesIE507Message.exportOperation,
      aesIE507Message.goodsShipment,
      Response(
        outcomeSuccessful = false,
        responseCode = eisErrorResponse.errorCode,
        error = Some(eisErrorResponse.errorMessage)
      )
    )
end AesIE507MessageAuditEvent

enum AesIE507MessageAuditType(val value: String) extends AuditType:
  case Success extends AesIE507MessageAuditType("IE507SubmissionSuccess")
  case Failure extends AesIE507MessageAuditType("IE507SubmissionFailure")
