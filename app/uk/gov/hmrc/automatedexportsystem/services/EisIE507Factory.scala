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

import uk.gov.hmrc.automatedexportsystem.models.IE507.*
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.AesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.IE507.eis.{EisIE507Body, EisIE507Header, EisIE507Message}
import uk.gov.hmrc.automatedexportsystem.models.eis.{EisIE507Request, EisIE507RequestHeaders}
import uk.gov.hmrc.automatedexportsystem.models.http.HttpHeader

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.{Inject, Singleton}

@Singleton
class EisIE507Factory @Inject() (clock: Clock):
  def request(
    aesIE507Message:           AesIE507Message,
    customsOfficeOfExitActual: CustomsOfficeOfExitActual,
    glcSplit:                  (TypeOfLocation, QualifierOfIdentification, UnLocode),
    eori:                      EoriNumber,
    authorization:             HttpHeader.Authorization,
    correlationId:             CorrelationId
  ): EisIE507Request =
    val instantNow: Instant = Instant.now(clock)

    val httpDateFormatter: DateTimeFormatter =
      DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC)

    val dateHeader: HttpHeader.Date =
      HttpHeader.Date(httpDateFormatter.format(instantNow))

    val headers: EisIE507RequestHeaders =
      EisIE507RequestHeaders(HttpHeader.CorrelationId(correlationId.value), authorization, dateHeader)

    val messageHeader: EisIE507Header =
      EisIE507Header(
        eori,
        LocalDateTime.ofInstant(instantNow, ZoneOffset.UTC),
        MessageIdentification(correlationId.value)
      )

    val messageBody: EisIE507Body = EisIE507Body(
      aesIE507Message.exportOperation,
      customsOfficeOfExitActual,
      getGoodsShipmentEis(
        aesIE507Message.goodsShipment,
        LocationOfGoodsEis(
          glcSplit._1,
          glcSplit._2,
          authorisationNumber = None,
          additionalIdentifier = None,
          unLocode = Some(glcSplit._3)
        )
      )
    )

    val message: EisIE507Message = EisIE507Message(messageHeader, messageBody)

    EisIE507Request(headers, message)
  end request

  private def getGoodsShipmentEis(
    goodsShipment:      GoodsShipment,
    locationOfGoodsEis: LocationOfGoodsEis
  ): GoodsShipmentEis =
    GoodsShipmentEis(
      ConsignmentEis(
        goodsShipment.consignment.modeOfTransportAtTheBorder,
        goodsShipment.consignment.referenceNumberUCR,
        goodsShipment.consignment.parentUcrId,
        goodsShipment.consignment.transportEquipment,
        locationOfGoodsEis,
        goodsShipment.consignment.activeBorderTransportMeans,
        goodsShipment.consignment.transportDocument
      ),
      goodsShipment.goodsItem
    )
end EisIE507Factory
