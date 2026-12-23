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

import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.verify
import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.mockito.MockitoSugar
import play.api.libs.json.{JsObject, Json, OWrites}
import uk.gov.hmrc.automatedexportsystem.models.audit.{AuditEvent, AuditType}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.audit.http.connector.AuditConnector

import scala.concurrent.ExecutionContext

class AuditServiceSpec extends AnyFreeSpecLike, Matchers, MockitoSugar:
  object TestData:
    val auditTypeValue: String = "TestAuditEvent"

    case class TestAuditEvent(a: String) extends AuditEvent[TestAuditEvent]:
      def auditType: AuditType = new AuditType:
        def value: String = auditTypeValue

    object TestAuditEvent:
      given oWrites: OWrites[TestAuditEvent] = Json.writes
  end TestData

  given ec: ExecutionContext = ExecutionContext.global

  given hc: HeaderCarrier = HeaderCarrier()

  val auditConnector: AuditConnector = mock

  val auditService: AuditService = AuditService(auditConnector)

  "AuditService" - {

    ".send" - {

      "should send an auditing event" in {
        val testAuditEvent: TestData.TestAuditEvent =
          TestData.TestAuditEvent("someEvent")

        val auditEventJsObject: JsObject = Json.obj("a" -> "someEvent")

        auditService.send(testAuditEvent)

        verify(auditConnector)
          .sendExplicitAudit(
            eqTo(TestData.auditTypeValue),
            eqTo(auditEventJsObject)
          )(using any[HeaderCarrier], any[ExecutionContext])
      }
    }
  }
