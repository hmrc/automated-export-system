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

package uk.gov.hmrc.automatedexportsystem.models.mongo

import com.mongodb.client.model.Projections
import org.mongodb.scala.Document
import org.mongodb.scala.bson.conversions.Bson

import java.time.Instant

object MongoAesIE507MessageProjections:
  val summaryProjection: Bson = Projections.fields(
    Projections.include("submissionId"),
    Projections.include("exportOperation"),
    Projections.computed("glc", "$goodsShipment.consignment.locationOfGoods.goodsLocationCode"),
    Projections.computed("ducr", "$goodsShipment.consignment.referenceNumberUCR"),
    Projections.include("updatedAt"),
    Projections.computed(
      "status",
      Document("""
          |{
          |  "$getField": {
          |    "field": "status",
          |    "input": {
          |      "$first": {
          |        "$sortArray": {
          |          "input": "$metadata",
          |          "sortBy": {
          |            "dateUpdated": -1,
          |            "dateCreated": -1
          |          }
          |        }
          |      }
          |    }
          |  }
          |}
          |""".stripMargin)
    ),
    Projections.excludeId()
  )

  def unresolvedNotificationsProjection(lastUpdatedBefore: Instant): Bson =
    Projections.fields(
      Projections.include("eoriNumber"),
      Projections.computed("mrn", "$exportOperation.mrn"),
      Projections.computed(
        "unresolvedEvents",
        Document(s"""{
             |  "$$filter": {
             |    "input": "$$metadata",
             |    "cond": {
             |      "$$and": [
             |        { "$$eq": [ "$$$$this.isPending", true ] },
             |        { "$$lte": [
             |          "$$$$this.dateUpdated",
             |          { "$$date": {
             |            "$$numberLong": "${lastUpdatedBefore.toEpochMilli}"
             |          } }
             |        ] }
             |      ]
             |    }
             |  }
             |}""".stripMargin)
      ),
      Projections.excludeId()
    )

  val nfrWarningProjection: Bson =
    Projections.fields(
      Projections.computed("mrn", "$exportOperation.mrn"),
      Projections.computed("ducr", "$goodsShipment.consignment.referenceNumberUCR"),
      Projections.excludeId()
    )
