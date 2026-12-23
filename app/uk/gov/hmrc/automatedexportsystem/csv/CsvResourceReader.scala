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

package uk.gov.hmrc.automatedexportsystem.csv

import org.apache.pekko.NotUsed
import org.apache.pekko.stream.connectors.csv.scaladsl.CsvParsing
import org.apache.pekko.stream.scaladsl.{Keep, Source, StreamConverters}
import org.apache.pekko.util.ByteString
import play.api.Environment
import uk.gov.hmrc.automatedexportsystem.errors.CsvResourceReaderError

import java.io.InputStream
import javax.inject.{Inject, Singleton}

@Singleton
class CsvResourceReader @Inject() (env: Environment):
  def read(csv: CsvResource): Either[CsvResourceReaderError, Source[List[ByteString], NotUsed]] =
    val csvPath: String = csv.path

    val resource: Either[CsvResourceReaderError, InputStream] =
      env
        .resourceAsStream(csvPath)
        .toRight(CsvResourceReaderError.CsvResourceNotFound(csvPath))

    resource
      .map(csv =>
        StreamConverters
          .fromInputStream(() => csv)
          .viaMat(CsvParsing.lineScanner())(Keep.right)
      )
