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

import cats.data.{EitherT, NonEmptyList}
import org.scalactic.source.Position
import org.scalatest.EitherValues
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpecLike
import org.scalatest.matchers.should.Matchers
import uk.gov.hmrc.automatedexportsystem.errors.{AesError, XmlFailedValidationError, XmlSchemaValidationError}

import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContext, Future}
import scala.xml.Elem

class XmlValidationServiceSpec extends AnyFreeSpecLike, Matchers, EitherValues, ScalaFutures:
  object TestData:
    object ValidAesIE507Xml:
      val allFields: Elem =
        <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
          <submissionId>700d2c74-f313-4dfb-89d3-0f9ad1bb9377</submissionId>
          <ExportOperation>
            <type>1</type>
            <MRN>26GB0000X6524786A9</MRN>
            <discrepanciesExist>0</discrepanciesExist>
            <splitIndicator>0</splitIndicator>
          </ExportOperation>
          <GoodsShipment>
            <Consignment>
              <modeOfTransportAtTheBorder>1</modeOfTransportAtTheBorder>
              <referenceNumberUCR>6GB536187624189-S458</referenceNumberUCR>
              <parentUCRID>GB/ABC-12345</parentUCRID>
              <TransportEquipment>
                <sequenceNumber>1</sequenceNumber>
                <containerIdentificationNumber>CONT1234567890123</containerIdentificationNumber>
                <numberOfSeals>2</numberOfSeals>
                <Seal>
                  <sequenceNumber>1</sequenceNumber>
                  <identifier>SEAL123</identifier>
                </Seal>
                <Seal>
                  <sequenceNumber>2</sequenceNumber>
                  <identifier>SEAL124</identifier>
                </Seal>
                <GoodsReference>
                  <sequenceNumber>1</sequenceNumber>
                  <declarationGoodsItemNumber>1</declarationGoodsItemNumber>
                </GoodsReference>
                <GoodsReference>
                  <sequenceNumber>2</sequenceNumber>
                  <declarationGoodsItemNumber>10</declarationGoodsItemNumber>
                </GoodsReference>
                <GoodsReference>
                  <sequenceNumber>3</sequenceNumber>
                  <declarationGoodsItemNumber>11</declarationGoodsItemNumber>
                </GoodsReference>
                <GoodsReference>
                  <sequenceNumber>4</sequenceNumber>
                  <declarationGoodsItemNumber>12</declarationGoodsItemNumber>
                </GoodsReference>
              </TransportEquipment>
              <LocationOfGoods>
                <goodsLocationCode>GBAUBELBELGVM</goodsLocationCode>
              </LocationOfGoods>
              <ActiveBorderTransportMeans>
                <typeOfIdentification>20</typeOfIdentification>
                <identificationNumber>IDNUMBER123</identificationNumber>
                <nationality>GB</nationality>
              </ActiveBorderTransportMeans>
              <TransportDocument>
                <sequenceNumber>1</sequenceNumber>
                <type>2</type>
                <referenceNumber>REF123</referenceNumber>
              </TransportDocument>
              <TransportDocument>
                <sequenceNumber>2</sequenceNumber>
                <type>2</type>
                <referenceNumber>REF124</referenceNumber>
              </TransportDocument>
            </Consignment>
            <GoodsItem>
              <declarationGoodsItemNumber>2</declarationGoodsItemNumber>
              <referenceNumberUCR>4AA09AZ(-//)</referenceNumberUCR>
              <Commodity>
                <GoodsMeasure>
                  <grossMass>1000.500000</grossMass>
                  <netMass>900.500000</netMass>
                </GoodsMeasure>
              </Commodity>
              <Packaging>
                <sequenceNumber>1</sequenceNumber>
                <typeOfPackages>PA</typeOfPackages>
                <numberOfPackages>10</numberOfPackages>
                <shippingMarks>MARKS123</shippingMarks>
              </Packaging>
              <Packaging>
                <sequenceNumber>2</sequenceNumber>
                <typeOfPackages>PA</typeOfPackages>
                <numberOfPackages>10</numberOfPackages>
                <shippingMarks>MARKS1234</shippingMarks>
              </Packaging>
            </GoodsItem>
            <GoodsItem>
              <declarationGoodsItemNumber>1</declarationGoodsItemNumber>
              <Commodity>
                <GoodsMeasure>
                  <grossMass>1000.500000</grossMass>
                  <netMass>900.500000</netMass>
                </GoodsMeasure>
              </Commodity>
              <Packaging>
                <sequenceNumber>1</sequenceNumber>
                <typeOfPackages>PA</typeOfPackages>
                <numberOfPackages>10</numberOfPackages>
                <shippingMarks>MARKS123</shippingMarks>
              </Packaging>
              <Packaging>
                <sequenceNumber>2</sequenceNumber>
                <typeOfPackages>PA</typeOfPackages>
                <numberOfPackages>10</numberOfPackages>
                <shippingMarks>MARKS1234</shippingMarks>
              </Packaging>
            </GoodsItem>
          </GoodsShipment>
        </aes:Submission>
      end allFields

      val noOptionals: Elem =
        <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
          <submissionId>700d2c74-f313-4dfb-89d3-0f9ad1bb9377</submissionId>
          <ExportOperation>
            <type>1</type>
            <MRN>26GB0000X6524786A9</MRN>
            <discrepanciesExist>0</discrepanciesExist>
            <splitIndicator>0</splitIndicator>
          </ExportOperation>
          <GoodsShipment>
            <Consignment>
              <referenceNumberUCR>6GB536187624189-S458</referenceNumberUCR>
              <LocationOfGoods>
                <goodsLocationCode>GBAUBELBELGVM</goodsLocationCode>
              </LocationOfGoods>
            </Consignment>
          </GoodsShipment>
        </aes:Submission>
    end ValidAesIE507Xml

    object InvalidAesIE507Xml:
      val missingRequired: Elem =
        <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
          <submissionId>6fb33641-6dc7-4a4f-adef-06238c13a317</submissionId>
          <ExportOperation>
            <type>1</type>
            <discrepanciesExist>0</discrepanciesExist>
            <splitIndicator>0</splitIndicator>
          </ExportOperation>
          <GoodsShipment>
            <Consignment>
              <modeOfTransportAtTheBorder>1</modeOfTransportAtTheBorder>
              <LocationOfGoods>
              </LocationOfGoods>
              <ActiveBorderTransportMeans>
                <typeOfIdentification>20</typeOfIdentification>
                <identificationNumber>IDNUMBER123</identificationNumber>
              </ActiveBorderTransportMeans>
              <TransportDocument>
                <sequenceNumber>1</sequenceNumber>
                <type>2</type>
                <referenceNumber>REF123</referenceNumber>
              </TransportDocument>
            </Consignment>
            <GoodsItem>
              <declarationGoodsItemNumber>1</declarationGoodsItemNumber>
              <referenceNumberUCR>4AA09AZ(-//)</referenceNumberUCR>
              <Commodity>
                <GoodsMeasure>
                  <netMass>900.500000</netMass>
                </GoodsMeasure>
              </Commodity>
              <Packaging>
                <sequenceNumber>1</sequenceNumber>
                <typeOfPackages>PA</typeOfPackages>
                <numberOfPackages>10</numberOfPackages>
                <shippingMarks>MARKS123</shippingMarks>
              </Packaging>
            </GoodsItem>
          </GoodsShipment>
        </aes:Submission>
      end missingRequired

      val badPatterns: Elem =
        <aes:Submission xmlns:aes="http://ecs.dgtaxud.ec">
          <submissionId></submissionId>
          <ExportOperation>
            <type></type>
            <MRN></MRN>
            <discrepanciesExist></discrepanciesExist>
            <splitIndicator></splitIndicator>
          </ExportOperation>
          <GoodsShipment>
            <Consignment>
              <referenceNumberUCR>6GB536187624189-S458</referenceNumberUCR>
              <LocationOfGoods>
                <goodsLocationCode>glc</goodsLocationCode>
              </LocationOfGoods>
            </Consignment>
          </GoodsShipment>
        </aes:Submission>
    end InvalidAesIE507Xml

    object ValidEisIE507Xml:
      val allFields: Elem =
        <n1:CC507C xmlns:n1="http://ecs.dgtaxud.ec">
          <Header>
            <messageSender>AH1237HAS</messageSender>
            <messageRecipient>NTA.XI</messageRecipient>
            <preparationDateAndTime>2026-01-01T00:00:00</preparationDateAndTime>
            <messageIdentification>12828HAH12</messageIdentification>
            <messageType>CC507C</messageType>
          </Header>
          <Body>
            <ExportOperation>
              <type>1</type>
              <MRN>45ABABCDEFGH0789D1</MRN>
              <discrepanciesExist>1</discrepanciesExist>
              <splitIndicator>0</splitIndicator>
            </ExportOperation>
            <CustomsOfficeOfExitActual>
              <referenceNumber>EFX0K19G</referenceNumber>
            </CustomsOfficeOfExitActual>
            <GoodsShipment>
              <Consignment>
                <modeOfTransportAtTheBorder>1</modeOfTransportAtTheBorder>
                <referenceNumberUCR>4AA09AZ(-//)</referenceNumberUCR>
                <parentUCRID>GB/AS9-0ZK129J81</parentUCRID>
                <TransportEquipment>
                  <sequenceNumber>709</sequenceNumber>
                  <containerIdentificationNumber>#81237181</containerIdentificationNumber>
                  <numberOfSeals>9</numberOfSeals>
                  <Seal>
                    <sequenceNumber>12</sequenceNumber>
                    <identifier>X12931293192S</identifier>
                  </Seal>
                  <GoodsReference>
                    <sequenceNumber>812</sequenceNumber>
                    <declarationGoodsItemNumber>4122</declarationGoodsItemNumber>
                  </GoodsReference>
                </TransportEquipment>
                <LocationOfGoods>
                  <typeOfLocation>z</typeOfLocation>
                  <qualifierOfIdentification>B</qualifierOfIdentification>
                  <authorisationNumber>J8182381</authorisationNumber>
                  <additionalIdentifier>AZ89</additionalIdentifier>
                  <UNLocode>JASJD812</UNLocode>
                </LocationOfGoods>
                <ActiveBorderTransportMeans>
                  <typeOfIdentification>23</typeOfIdentification>
                  <identificationNumber>AJS81824K</identificationNumber>
                  <nationality>GB</nationality>
                </ActiveBorderTransportMeans>
                <TransportDocument>
                  <sequenceNumber>83712</sequenceNumber>
                  <type>3812</type>
                  <referenceNumber>AJSDJASDKAK1238138AJSD3145KAJHZH1</referenceNumber>
                </TransportDocument>
              </Consignment>
              <GoodsItem>
                <declarationGoodsItemNumber>42</declarationGoodsItemNumber>
                <referenceNumberUCR>#1293911</referenceNumberUCR>
                <Commodity>
                  <GoodsMeasure>
                    <grossMass>189.00</grossMass>
                    <netMass>150.25</netMass>
                  </GoodsMeasure>
                </Commodity>
                <Packaging>
                  <sequenceNumber>482</sequenceNumber>
                  <typeOfPackages>XX</typeOfPackages>
                  <numberOfPackages>981722</numberOfPackages>
                  <shippingMarks>KLMYAJAS26DH9182371</shippingMarks>
                </Packaging>
              </GoodsItem>
            </GoodsShipment>
          </Body>
        </n1:CC507C>
      end allFields

      val noOptionals: Elem =
        <n1:CC507C xmlns:n1="http://ecs.dgtaxud.ec">
          <Header>
            <messageSender>AH1237HAS</messageSender>
            <messageRecipient>NTA.XI</messageRecipient>
            <preparationDateAndTime>2026-01-01T00:00:00</preparationDateAndTime>
            <messageIdentification>12828HAH12</messageIdentification>
            <messageType>CC507C</messageType>
          </Header>
          <Body>
            <ExportOperation>
              <type>1</type>
              <MRN>45ABABCDEFGH0789D1</MRN>
              <discrepanciesExist>1</discrepanciesExist>
              <splitIndicator>0</splitIndicator>
            </ExportOperation>
            <CustomsOfficeOfExitActual>
              <referenceNumber>EFX0K19G</referenceNumber>
            </CustomsOfficeOfExitActual>
          </Body>
        </n1:CC507C>
    end ValidEisIE507Xml

    object InvalidEisIE507Xml:
      val missingRequired: Elem =
        <n1:CC507C xmlns:n1="http://ecs.dgtaxud.ec">
          <Header>
            <messageSender>AH1237HAS</messageSender>
            <messageRecipient>NTA.XI</messageRecipient>
            <preparationDateAndTime>2026-01-01T00:00:00</preparationDateAndTime>
            <messageIdentification>12828HAH12</messageIdentification>
          </Header>
          <Body>
            <ExportOperation>
              <type>1</type>
              <MRN>45ABABCDEFGH0789D1</MRN>
              <discrepanciesExist>1</discrepanciesExist>
            </ExportOperation>
            <CustomsOfficeOfExitActual>
            </CustomsOfficeOfExitActual>
          </Body>
        </n1:CC507C>

      val badPatterns: Elem =
        <n1:CC507C xmlns:n1="http://ecs.dgtaxud.ec">
          <Header>
            <messageSender>AH1237HAS</messageSender>
            <messageRecipient>NTA.XI</messageRecipient>
            <preparationDateAndTime>2026-01-01</preparationDateAndTime>
            <messageIdentification>12828HAH12</messageIdentification>
            <messageType>CC507</messageType>
          </Header>
          <Body>
            <ExportOperation>
              <type>1</type>
              <MRN>45ABABCDEFGH0789</MRN>
              <discrepanciesExist>1</discrepanciesExist>
              <splitIndicator>0</splitIndicator>
            </ExportOperation>
            <CustomsOfficeOfExitActual>
              <referenceNumber>EFX0K19</referenceNumber>
            </CustomsOfficeOfExitActual>
          </Body>
        </n1:CC507C>
  end TestData

  given ec: ExecutionContext = ExecutionContext.global

  override given patienceConfig: PatienceConfig = PatienceConfig(1500.millis, 15.millis)

  "EisIE507XmlValidationService" - {
    val xmlValidationService: XmlValidationService = EisIE507XmlValidationService()

    "should validate an XML document" - {

      "successfully" - {

        "when processing an IE507 document conforming to the XSD schema" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.ValidEisIE507Xml.allFields)

          result.value.futureValue.value shouldBe ()
        }

        "when processing an IE507 document conforming to the XSD schema, with no optionals" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.ValidEisIE507Xml.noOptionals)

          result.value.futureValue.value shouldBe ()
        }
      }

      "unsuccessfully" - {

        "when processing an IE507 document with missing required elements" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.InvalidEisIE507Xml.missingRequired)

          result.value.futureValue.left.value shouldBe XmlFailedValidationError(
            NonEmptyList.of(
              XmlSchemaValidationError(
                7,
                20,
                "cvc-complex-type.2.4.b: The content of element 'Header' is not complete. One of '{messageType}' is expected."
              ),
              XmlSchemaValidationError(
                13,
                31,
                "cvc-complex-type.2.4.b: The content of element 'ExportOperation' is not complete. One of '{splitIndicator}' is expected."
              ),
              XmlSchemaValidationError(
                15,
                41,
                "cvc-complex-type.2.4.b: The content of element 'CustomsOfficeOfExitActual' is not complete. One of '{referenceNumber}' is expected."
              )
            )
          )
        }

        "when processing an IE507 document where elements don't match the patterns" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.InvalidEisIE507Xml.badPatterns)

          result.value.futureValue.left.value shouldBe XmlFailedValidationError(
            NonEmptyList.of(
              XmlSchemaValidationError(
                5,
                72,
                raw"cvc-pattern-valid: Value '2026-01-01' is not facet-valid with respect to pattern '\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}' for type 'UK_PreparationDateAndTimeContentType'."
              ),
              XmlSchemaValidationError(5, 72, "cvc-type.3.1.3: The value '2026-01-01' of element 'preparationDateAndTime' is not valid."),
              XmlSchemaValidationError(
                7,
                45,
                "cvc-pattern-valid: Value 'CC507' is not facet-valid with respect to pattern 'CC507C' for type 'UK_messageCode507'."
              ),
              XmlSchemaValidationError(7, 45, "cvc-type.3.1.3: The value 'CC507' of element 'messageType' is not valid."),
              XmlSchemaValidationError(
                12,
                42,
                "cvc-pattern-valid: Value '45ABABCDEFGH0789' is not facet-valid with respect to pattern '([2][4-9]|[3-9][0-9])[A-Z]{2}[A-Z0-9]{12}[A-E][0-9]' for type 'UK_MRNType'."
              ),
              XmlSchemaValidationError(12, 42, "cvc-type.3.1.3: The value '45ABABCDEFGH0789' of element 'MRN' is not valid."),
              XmlSchemaValidationError(
                17,
                57,
                "cvc-pattern-valid: Value 'EFX0K19' is not facet-valid with respect to pattern '[A-Z]{2}[A-Z0-9]{6}' for type 'UK_ReferenceNumberType'."
              ),
              XmlSchemaValidationError(17, 57, "cvc-type.3.1.3: The value 'EFX0K19' of element 'referenceNumber' is not valid.")
            )
          )
        }

      }
    }
  }

  "AesIE507XmlValidationService" - {
    val xmlValidationService: XmlValidationService = AesIE507XmlValidationService()

    "should validate an XML document" - {

      "successfully" - {

        "when processing an IE507 document conforming to the XSD schema" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.ValidAesIE507Xml.allFields)

          result.value.futureValue.value shouldBe ()
        }

        "when processing an IE507 document conforming to the XSD schema, with no optionals" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.ValidAesIE507Xml.noOptionals)

          result.value.futureValue.value shouldBe ()
        }
      }

      "unsuccessfully" - {

        "when processing an IE507 document with missing required elements" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.InvalidAesIE507Xml.missingRequired)

          result.value.futureValue.left.value shouldBe
            XmlFailedValidationError(
              NonEmptyList.of(
                XmlSchemaValidationError(
                  5,
                  33,
                  "cvc-complex-type.2.4.a: Invalid content was found starting with element 'discrepanciesExist'. One of '{MRN}' is expected."
                ),
                XmlSchemaValidationError(
                  11,
                  32,
                  "cvc-complex-type.2.4.a: Invalid content was found starting with element 'LocationOfGoods'. One of '{referenceNumberUCR}' is expected."
                ),
                XmlSchemaValidationError(
                  12,
                  33,
                  "cvc-complex-type.2.4.b: The content of element 'LocationOfGoods' is not complete. One of '{goodsLocationCode}' is expected."
                ),
                XmlSchemaValidationError(
                  28,
                  28,
                  "cvc-complex-type.2.4.a: Invalid content was found starting with element 'netMass'. One of '{grossMass}' is expected."
                )
              )
            )
        }

        "when processing an IE507 document where elements don't match the patterns" in {
          val result: EitherT[Future, AesError, Unit] =
            xmlValidationService.validate(TestData.InvalidAesIE507Xml.badPatterns)

          result.value.futureValue.left.value shouldBe
            XmlFailedValidationError(
              NonEmptyList.of(
                XmlSchemaValidationError(
                  2,
                  40,
                  "cvc-pattern-valid: Value '' is not facet-valid with respect to pattern '.{1,36}' for type 'UK_AlphaNumeric36Type'."
                ),
                XmlSchemaValidationError(2, 40, "cvc-type.3.1.3: The value '' of element 'submissionId' is not valid."),
                XmlSchemaValidationError(
                  4,
                  26,
                  "cvc-pattern-valid: Value '' is not facet-valid with respect to pattern '[1-3]{1}' for type 'UK_OneToThreeType'."
                ),
                XmlSchemaValidationError(4, 26, "cvc-type.3.1.3: The value '' of element 'type' is not valid."),
                XmlSchemaValidationError(
                  5,
                  24,
                  "cvc-pattern-valid: Value '' is not facet-valid with respect to pattern '([2][4-9]|[3-9][0-9])[A-Z]{2}[A-Z0-9]{12}[A-E][0-9]' for type 'UK_MRNType'."
                ),
                XmlSchemaValidationError(5, 24, "cvc-type.3.1.3: The value '' of element 'MRN' is not valid."),
                XmlSchemaValidationError(
                  6,
                  54,
                  "cvc-enumeration-valid: Value '' is not facet-valid with respect to enumeration '[0, 1]'. It must be a value from the enumeration."
                ),
                XmlSchemaValidationError(6, 54, "cvc-type.3.1.3: The value '' of element 'discrepanciesExist' is not valid."),
                XmlSchemaValidationError(
                  7,
                  46,
                  "cvc-enumeration-valid: Value '' is not facet-valid with respect to enumeration '[0, 1]'. It must be a value from the enumeration."
                ),
                XmlSchemaValidationError(7, 46, "cvc-type.3.1.3: The value '' of element 'splitIndicator' is not valid."),
                XmlSchemaValidationError(
                  13,
                  59,
                  "cvc-pattern-valid: Value 'glc' is not facet-valid with respect to pattern '([a-zA-Z]{2})([a-zA-Z0-9])([a-zA-Z0-9])([a-zA-Z0-9]+)' for type 'UK_GLCType'."
                ),
                XmlSchemaValidationError(13, 59, "cvc-type.3.1.3: The value 'glc' of element 'goodsLocationCode' is not valid.")
              )
            )
        }
      }
    }
  }
