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

package uk.gov.hmrc.automatedexportsystem.errors

import cats.data.NonEmptyList
import uk.gov.hmrc.automatedexportsystem.errors.ResponseCode.*

import scala.xml.SAXParseException

sealed trait AesError:
  val message:      String
  val responseCode: ResponseCode
  val exception:    Option[Throwable]

enum SchemaError(val message: String, val responseCode: ResponseCode, val exception: Option[Throwable]) extends AesError:
  case SchemaNotFoundError(xsdPath: String) extends SchemaError(s"XSD Schema not found: $xsdPath", InternalServerError, None)
  case SchemaParseError(xsdError: SchemaError.XsdStructureError) extends SchemaError("XSD Schema could not be parsed", UnprocessableEntity, None)

object SchemaError:
  case class XsdStructureError(line: Int, column: Int, message: String)

  object XsdStructureError:
    def fromSaxe(saxe: SAXParseException): XsdStructureError =
      XsdStructureError(saxe.getLineNumber, saxe.getColumnNumber, saxe.getMessage)
end SchemaError

final case class XmlSchemaValidationError(line: Int, column: Int, message: String)

object XmlSchemaValidationError:
  def fromSaxe(saxe: SAXParseException): XmlSchemaValidationError =
    XmlSchemaValidationError(saxe.getLineNumber, saxe.getColumnNumber, saxe.getMessage)

final case class XmlFailedValidationError(errors: NonEmptyList[XmlSchemaValidationError]) extends AesError:
  val message:      String            = "XML failed schema validation"
  val responseCode: ResponseCode      = BadRequest
  val exception:    Option[Exception] = None

enum RequestError(val message: String, val responseCode: ResponseCode) extends AesError:
  val exception: Option[Throwable] = None

  case ExpectedXmlBodyError extends RequestError("The body of the request is not valid XML", UnsupportedMediaType)
  case MissingContentTypeHeader extends RequestError("Request Content-Type header is missing", UnsupportedMediaType)
  case ContentTypeNotUtf8Error extends RequestError("Request Content-Type charset is not UTF-8", UnsupportedMediaType)
  case MissingAuthorizationHeader extends RequestError("Request Authorization header is missing", Unauthorized)
  case InvalidAuthorizationToken extends RequestError("Authorization Bearer token is invalid", Unauthorized)

enum XmlReaderError(val path: String, val message: String):
  case Missing(override val path: String) extends XmlReaderError(path, "Element is missing")
  case ParseError(override val path: String, override val message: String) extends XmlReaderError(path, message)

final case class XmlFailedReadError(errors: NonEmptyList[XmlReaderError]) extends AesError:
  val message:      String            = "XML failed deserialization"
  val responseCode: ResponseCode      = UnprocessableEntity
  val exception:    Option[Throwable] = None

enum MongoError(val message: String, val responseCode: ResponseCode, val exception: Option[Throwable]) extends AesError:
  case DocumentNotFound(details: String) extends MongoError(s"Document not found: $details", NotFound, None)
  case UnexpectedError(ex: Throwable) extends MongoError("Unexpected error encountered while performing DB query", InternalServerError, Some(ex))
  case WriteUnacknowledgedError extends MongoError("Unacknowledged write detected. Data persistence state unknown", InternalServerError, None)

enum SubmissionServiceError(val message: String, val responseCode: ResponseCode) extends AesError:
  val exception: Option[Throwable] = None

  case SubmissionOperationFailure(override val message: String) extends SubmissionServiceError(message, InternalServerError)
  case SubmissionNotFound(override val message: String) extends SubmissionServiceError(message, NotFound)

enum ConnectorError(
  val details:      String,
  val method:       String,
  val url:          String,
  val responseCode: ResponseCode,
  val exception:    Option[Throwable]
) extends AesError:
  val message: String = s"Error on $method request to $url. $details"

  case ResponseBodyNotXmlError(
    override val method:    String,
    override val url:       String,
    override val exception: Option[Throwable]
  ) extends ConnectorError("Response body was not valid XML", method, url, BadGateway, exception)

  case ResponseBodyXmlReadError(
    override val method: String,
    override val url:    String,
    errors:              NonEmptyList[XmlReaderError]
  ) extends ConnectorError("Response body XML failed deserialization", method, url, InternalServerError, None)

  case UnexpectedStatusError(
    override val method: String,
    override val url:    String,
    status:              Int
  ) extends ConnectorError(s"Response status $status was not expected", method, url, BadGateway, None)

  case UnexpectedError(
    override val method: String,
    override val url:    String,
    ex:                  Throwable
  ) extends ConnectorError(s"Unexpected error encountered while performing request", method, url, InternalServerError, Some(ex))

enum EisServiceError(val message: String, val responseCode: ResponseCode) extends AesError:
  val exception: Option[Throwable] = None

  case SubmissionFailedError(override val message: String) extends EisServiceError(message, InternalServerError)
  case GlcWrongPattern extends EisServiceError("GoodsLocationCode format is incorrect", UnprocessableEntity)

enum CsvResourceReaderError(val message: String):
  case CsvResourceNotFound(path: String) extends CsvResourceReaderError(s"CSV resource $path not found")

enum StringParserError(val message: String):
  case EmptyString extends StringParserError("Value is empty")
  case ParseError(override val message: String) extends StringParserError(message)

enum CsvMapperError(val message: String, val col: String):
  case MissingColumn(override val col: String) extends CsvMapperError(s"Column `$col` missing", col)
  case ParseError(override val message: String, override val col: String) extends CsvMapperError(message, col)

enum CsvLoaderError(val message: String):
  case ReadFailed(error: CsvResourceReaderError) extends CsvLoaderError(error.message)
  case MappingFailed(
    row:          Long,
    expectedType: String,
    errors:       NonEmptyList[CsvMapperError]
  ) extends CsvLoaderError(s"Failed to map row $row to $expectedType")
  case EmptyCsvResource(path: String) extends CsvLoaderError(s"CSV resource $path is empty")
