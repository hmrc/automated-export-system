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

package uk.gov.hmrc.automatedexportsystem.models.IE507

import play.api.libs.json.{Format, Json}
import uk.gov.hmrc.automatedexportsystem.xml.XmlWriter.toXml
import uk.gov.hmrc.automatedexportsystem.xml.{XmlReader, XmlWriter}

import scala.util.matching.Regex

final case class GoodsLocationCode(value: String) extends AnyVal

object GoodsLocationCode:
  given mongoFormat: Format[GoodsLocationCode] = Json.valueFormat

  given goodsLocationCodeXmlWriter: XmlWriter[GoodsLocationCode] =
    (o, label) => o.value.toXml(label)

  given goodsLocationCodeXmlReader: XmlReader[GoodsLocationCode] =
    XmlReader.stringReader.map(GoodsLocationCode.apply)

  val regex: Regex = "^([a-zA-Z]{2})([a-zA-Z0-9])([a-zA-Z0-9])([a-zA-Z0-9]+)$".r
