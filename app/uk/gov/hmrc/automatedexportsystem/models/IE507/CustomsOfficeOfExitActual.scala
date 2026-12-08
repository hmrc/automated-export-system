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
import uk.gov.hmrc.automatedexportsystem.xml.{XmlPath, XmlReader, XmlRootTag, XmlWriter}

case class CustomsOfficeOfExitActual(referenceNumber: ReferenceNumber)

object CustomsOfficeOfExitActual:
  given mongoFormat: Format[CustomsOfficeOfExitActual] = Json.format[CustomsOfficeOfExitActual]

  given customsOfficeOfExitActualTag: XmlRootTag[CustomsOfficeOfExitActual] = XmlRootTag("CustomsOfficeOfExitActual")

  given customsOfficeOfExitActualXmlWriter: XmlWriter[CustomsOfficeOfExitActual] =
    (o, label) => XmlWriter.elem(label, o.referenceNumber.toXml("referenceNumber"))

  given customsOfficeOfExitActualXmlReader: XmlReader[CustomsOfficeOfExitActual] =
    XmlReader.nonEmptyReader { (xml, path) =>
      (XmlPath \ "referenceNumber")
        .read[ReferenceNumber](xml, path)
        .map(CustomsOfficeOfExitActual.apply)
    }

  val BelfastMaritime = CustomsOfficeOfExitActual(ReferenceNumber("XI000142"))
