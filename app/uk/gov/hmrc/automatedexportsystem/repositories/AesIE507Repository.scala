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

package uk.gov.hmrc.automatedexportsystem.repositories

import cats.data.{EitherT, NonEmptyList}
import com.google.inject.ImplementedBy
import com.mongodb.client.model.{IndexModel, IndexOptions, Sorts}
import com.mongodb.{MongoNotPrimaryException, MongoSocketException, MongoTimeoutException}
import org.apache.pekko.pattern.RetrySupport
import org.bson.BsonValue
import org.bson.codecs.Codec
import org.mongodb.scala.bson.conversions.Bson
import org.mongodb.scala.model.*
import org.mongodb.scala.result.UpdateResult
import org.mongodb.scala.{Document, MongoCollection, MongoException, bson}
import com.mongodb.{ErrorCategory, MongoWriteException}
import play.api.Logging
import play.api.libs.json.Json
import uk.gov.hmrc.automatedexportsystem.config.AppConfig
import uk.gov.hmrc.automatedexportsystem.errors.MongoError
import uk.gov.hmrc.automatedexportsystem.models.IE507.aes.SubmissionId
import uk.gov.hmrc.automatedexportsystem.models.IE507.{CorrelationId, EoriNumber, ExportOperationType, Mrn}
import uk.gov.hmrc.automatedexportsystem.models.mongo.read.{MongoAesIE507MessageNfrWarning, MongoAesIE507MessageSummary, MongoAesIE507MessageUnresolvedNotifications}
import uk.gov.hmrc.automatedexportsystem.models.mongo.write.MongoAesIE507Message
import uk.gov.hmrc.automatedexportsystem.models.mongo.{MongoAesIE507MessageProjections, SingleUpdateStatus}
import uk.gov.hmrc.automatedexportsystem.models.notification.{NotificationError, NotificationEvent, NotificationEventStatus}
import uk.gov.hmrc.mongo.MongoComponent
import uk.gov.hmrc.mongo.play.json.{Codecs, PlayMongoRepository}

import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

@ImplementedBy(classOf[AesIE507RepositoryImpl])
trait AesIE507Repository:
  def collection: MongoCollection[MongoAesIE507Message]

  def ensureIndexes(): Future[Seq[String]]

  def getMessages(eori: EoriNumber): EitherT[Future, MongoError, NonEmptyList[MongoAesIE507MessageSummary]]

  def getMessage(eori: EoriNumber, submissionId: SubmissionId): EitherT[Future, MongoError, MongoAesIE507Message]

  def submit(submission: MongoAesIE507Message): EitherT[Future, MongoError, SingleUpdateStatus]

  def cancel(
    eori:                          EoriNumber,
    submissionId:                  SubmissionId,
    cancellationNotificationEvent: NotificationEvent,
    updatedAt:                     Instant
  ): EitherT[Future, MongoError, SingleUpdateStatus]

  def getMessageByNotification(
    eori:          EoriNumber,
    mrn:           Mrn,
    correlationId: CorrelationId
  ): EitherT[Future, MongoError, MongoAesIE507Message]

  def updateNotification(
    eori:          EoriNumber,
    mrn:           Mrn,
    correlationId: CorrelationId,
    updatedAt:     Instant,
    status:        NotificationEventStatus,
    errors:        Option[NonEmptyList[NotificationError]]
  ): EitherT[Future, MongoError, SingleUpdateStatus]

  def pushNotificationAfterDiversion(
    eori:              EoriNumber,
    mrn:               Mrn,
    correlationId:     CorrelationId,
    notificationEvent: NotificationEvent
  ): EitherT[Future, MongoError, SingleUpdateStatus]

  def markNfrWarning2(
    submittedBefore: Instant
  ): EitherT[Future, MongoError, List[MongoAesIE507MessageNfrWarning]]

  def getUnresolvedNotificationsMessages(
    lastUpdatedBefore: Instant
  ): EitherT[Future, MongoError, NonEmptyList[MongoAesIE507MessageUnresolvedNotifications]]

object AesIE507Repository:
  val NfrWarning2Field: String = "nfrWarning2"
  val BatchIdField:     String = "batchId"

@Singleton
class AesIE507RepositoryImpl @Inject() (
  mongoComponent: MongoComponent,
  appConfig:      AppConfig
)(using protected val executionContext: ExecutionContext)
    extends PlayMongoRepository[MongoAesIE507Message](
      collectionName = "aes-ie507",
      mongoComponent = mongoComponent,
      domainFormat = MongoAesIE507Message.mongoFormat,
      replaceIndexes = appConfig.replaceIndexes,
      indexes = Seq(
        IndexModel(
          Indexes.ascending("submissionId"),
          IndexOptions()
            .name("submissionId_unique")
            .unique(true)
        ),
        IndexModel(
          Indexes.ascending("metadata.isPending")
        ),
        IndexModel(
          Indexes.ascending("updatedAt"),
          IndexOptions().expireAfter(appConfig.documentTtl, TimeUnit.SECONDS)
        ),
        IndexModel(
          Indexes.compoundIndex(
            Indexes.ascending("eoriNumber"),
            Indexes.ascending("submissionId")
          )
        ),
        IndexModel(
          Indexes.ascending(AesIE507Repository.BatchIdField),
          IndexOptions()
            .name(AesIE507Repository.BatchIdField)
            .sparse(true)
        )
      ),
      extraCodecs = Seq(
        Codecs.playFormatCodec(MongoAesIE507MessageSummary.mongoFormat),
        Codecs.playFormatCodec(MongoAesIE507MessageUnresolvedNotifications.mongoFormat),
        Codecs.playFormatCodec(NotificationEvent.mongoFormat),
        Codecs.playFormatCodec(NotificationError.mongoFormat),
        Codecs.playFormatCodec(MongoAesIE507MessageNfrWarning.mongoFormat)
      )
    ),
      AesIE507Repository,
      Logging:

  import AesIE507Repository.{BatchIdField, NfrWarning2Field}

  def getMessages(eori: EoriNumber): EitherT[Future, MongoError, NonEmptyList[MongoAesIE507MessageSummary]] =
    val pipeline: Seq[Bson] = Seq(
      Aggregates.filter(Filters.eq("eoriNumber", eori.value)),
      Aggregates.project(MongoAesIE507MessageProjections.summaryProjection),
      Aggregates.sort(Sorts.descending("updatedAt"))
    )

    retryOperation("getMessages", Map("eori" -> eori.value)) {
      collection
        .aggregate[MongoAesIE507MessageSummary](pipeline)
        .toFuture()
        .map { messageSummaries =>
          NonEmptyList
            .fromList(messageSummaries.toList)
            .toRight {
              documentNotFound(
                operationName = "getMessages",
                context = Map(
                  "eoriNumber" -> eori.value
                ),
                details = s"No documents found for EORI: ${eori.value}"
              )
            }
        }
    }

  def getMessage(
    eori:         EoriNumber,
    submissionId: SubmissionId
  ): EitherT[Future, MongoError, MongoAesIE507Message] =
    retryOperation(
      operationName = "getMessage",
      context = Map("eoriNumber" -> eori.value, "submissionId" -> submissionId.value.toString)
    ) {
      collection
        .find(
          Filters.and(
            Filters.eq("eoriNumber", eori.value),
            Filters.eq("submissionId", submissionId.value.toString)
          )
        )
        .headOption()
        .map(
          _.toRight {
            documentNotFound(
              operationName = "getMessage",
              context = Map(
                "eoriNumber"   -> eori.value,
                "submissionId" -> submissionId.value.toString
              ),
              details = s"No document found for EORI: ${eori.value} and submissionId: ${submissionId.value}"
            )
          }
        )
    }
  end getMessage

  def submit(submission: MongoAesIE507Message): EitherT[Future, MongoError, SingleUpdateStatus] =
    val sid:           String = submission.submissionId.value.toString
    val eori:          String = submission.eoriNumber.value
    val operationName: String = "submitUpsert"

    retryOperation(
      operationName,
      context = Map("submissionId" -> sid)
    ) {
      val filter =
        Filters.and(
          Filters.eq("submissionId", sid),
          Filters.eq("eoriNumber", eori)
        )

      collection
        .find(filter)
        .headOption()
        .flatMap { existingSubmission =>
          val submissionWithMetadata =
            existingSubmission.fold(submission) { existing =>
              val newCorrelationIds =
                submission.metadata.toList.map(_.correlationId).toSet

              val existingMetadata =
                existing.metadata.toList.filterNot(event => newCorrelationIds.contains(event.correlationId))

              submission.copy(
                metadata = NonEmptyList.fromListUnsafe(
                  existingMetadata ++ submission.metadata.toList
                )
              )
            }

          collection
            .replaceOne(
              filter,
              submissionWithMetadata,
              ReplaceOptions().upsert(true)
            )
            .toFuture()
        }
        .map(updateResult =>
          getUpdateStatus(
            updateResult,
            operationName,
            context = Map(
              "eoriNumber"   -> eori,
              "submissionId" -> sid
            )
          )(acknowledgedUpdateResult =>
            val upsertedId: BsonValue = acknowledgedUpdateResult.getUpsertedId

            val updateStatus: SingleUpdateStatus =
              if upsertedId != null then SingleUpdateStatus.Upserted(operationName)
              else SingleUpdateStatus.Updated(operationName)

            Right(updateStatus)
          )
        )
        .recover {
          case e: MongoWriteException if e.getError.getCategory == ErrorCategory.DUPLICATE_KEY =>
            Left(
              MongoError.DocumentNotFound(
                s"No match for submissionId: $sid and eori: $eori"
              )
            )
        }
    }
  end submit

  def cancel(
    eori:                          EoriNumber,
    submissionId:                  SubmissionId,
    cancellationNotificationEvent: NotificationEvent,
    updatedAt:                     Instant
  ): EitherT[Future, MongoError, SingleUpdateStatus] =
    val operationName: String = "cancel"

    val filter: Bson = Filters.and(
      Filters.eq("eoriNumber", eori.value),
      Filters.eq("submissionId", submissionId.value.toString)
    )

    val exportOperationTypeCancel: Int = ExportOperationType.Cancel.status

    val notificationEventJson: String =
      Json.stringify(Json.toJson(cancellationNotificationEvent)(using NotificationEvent.mongoFormat))
    val update: Seq[Bson] =
      Seq(
        Document(s"""{
                    |  "$$set": {
                    |    "updatedAt": {
                    |      "$$cond": [
                    |          { "$$ne": ["$$exportOperation.exportOperationType", $exportOperationTypeCancel] },
                    |          { "$$date": { "$$numberLong": "${updatedAt.toEpochMilli}" } },
                    |          "$$updatedAt"
                    |      ]
                    |    },
                    |    "exportOperation.exportOperationType": $exportOperationTypeCancel,
                    |     "metadata": {
                    |          "$$cond": [
                    |             { "$$ne": ["$$exportOperation.exportOperationType", $exportOperationTypeCancel] },
                    |             { "$$concatArrays": ["$$metadata", [$notificationEventJson]] },
                    |              "$$metadata"
                    |          ]
                    |        }
                    |     }
                    |}""".stripMargin)
      )

    retryOperation(
      operationName,
      context = Map("submissionId" -> submissionId.value.toString)
    ) {
      collection
        .updateOne(filter, update)
        .toFuture()
        .map(updateResult =>
          getUpdateStatus(
            updateResult,
            operationName,
            context = Map(
              "eoriNumber"   -> eori.value,
              "submissionId" -> submissionId.value.toString
            )
          )(acknowledgedUpdateResult =>
            val matchedCount:  Long = acknowledgedUpdateResult.getMatchedCount
            val modifiedCount: Long = acknowledgedUpdateResult.getModifiedCount

            if matchedCount == 0 then
              Left(
                documentNotFound(
                  operationName = operationName,
                  context = Map(
                    "eoriNumber"   -> eori.value,
                    "submissionId" -> submissionId.value.toString
                  ),
                  details = s"No document found for submissionId: ${submissionId.value}"
                )
              )
            else if modifiedCount == 0 then Right(SingleUpdateStatus.AlreadyUpToDate(operationName))
            else Right(SingleUpdateStatus.Updated(operationName))
          )
        )
    }
  end cancel

  def getMessageByNotification(
    eori:          EoriNumber,
    mrn:           Mrn,
    correlationId: CorrelationId
  ): EitherT[Future, MongoError, MongoAesIE507Message] =
    retryOperation(
      operationName = "getMessageByNotification",
      context = Map(
        "eoriNumber"    -> eori.value,
        "mrn"           -> mrn.value,
        "correlationId" -> correlationId.value
      )
    ) {
      collection
        .find(
          Filters.and(
            Filters.eq("eoriNumber", eori.value),
            Filters.eq("exportOperation.mrn", mrn.value),
            Filters.eq("metadata.correlationId", correlationId.value)
          )
        )
        .headOption()
        .map(
          _.toRight {
            documentNotFound(
              operationName = "getMessageByNotification",
              context = Map(
                "eoriNumber"    -> eori.value,
                "mrn"           -> mrn.value,
                "correlationId" -> correlationId.value
              ),
              details = s"No document found for EORI: ${eori.value}, MRN: ${mrn.value}, with" +
                s" a notification event with correlationId: ${correlationId.value}"
            )
          }
        )
    }
  end getMessageByNotification

  def updateNotification(
    eori:          EoriNumber,
    mrn:           Mrn,
    correlationId: CorrelationId,
    updatedAt:     Instant,
    status:        NotificationEventStatus,
    errors:        Option[NonEmptyList[NotificationError]]
  ): EitherT[Future, MongoError, SingleUpdateStatus] =
    val operationName: String = "updateNotification"

    val filter: Bson =
      Filters.and(
        Filters.eq("eoriNumber", eori.value),
        Filters.eq("exportOperation.mrn", mrn.value),
        Filters.elemMatch(
          "metadata",
          Filters.and(
            Filters.eq("correlationId", correlationId.value),
            Filters.eq("isPending", true)
          )
        )
      )

    val errorsUpdate: Bson =
      errors
        .map(notificationErrors => Updates.set("metadata.$.errors", notificationErrors.toList))
        .getOrElse(Updates.unset("metadata.$.errors"))

    val update: Bson =
      Updates.combine(
        Updates.set("metadata.$.dateUpdated", updatedAt),
        Updates.set("metadata.$.isPending", false),
        Updates.set("metadata.$.status", status.status),
        errorsUpdate
      )

    retryOperation(
      operationName,
      context = Map(
        "eoriNumber"    -> eori.value,
        "mrn"           -> mrn.value,
        "correlationId" -> correlationId.value
      )
    ) {
      collection
        .updateOne(filter, update)
        .toFuture()
        .map(updateResult =>
          getUpdateStatus(
            updateResult,
            operationName,
            context = Map(
              "eoriNumber"    -> eori.value,
              "mrn"           -> mrn.value,
              "correlationId" -> correlationId.value
            )
          )(acknowledgedUpdateResult =>
            val matchedCount:  Long = acknowledgedUpdateResult.getMatchedCount
            val modifiedCount: Long = acknowledgedUpdateResult.getModifiedCount

            if matchedCount == 0 then
              Left(
                documentNotFound(
                  operationName = operationName,
                  context = Map(
                    "eoriNumber"    -> eori.value,
                    "mrn"           -> mrn.value,
                    "correlationId" -> correlationId.value
                  ),
                  details = s"No document found for EORI: ${eori.value}, MRN: ${mrn.value}, with" +
                    s" a notification event with correlationId: ${correlationId.value}"
                )
              )
            else if modifiedCount == 0 then Right(SingleUpdateStatus.AlreadyUpToDate(operationName))
            else Right(SingleUpdateStatus.Updated(operationName))
          )
        )
    }
  end updateNotification

  def pushNotificationAfterDiversion(
    eori:              EoriNumber,
    mrn:               Mrn,
    correlationId:     CorrelationId,
    notificationEvent: NotificationEvent
  ): EitherT[Future, MongoError, SingleUpdateStatus] =
    val operationName: String = "pushNotification"

    val awaitingStatus: Int = NotificationEventStatus.Awaiting.status

    val filter: Bson =
      Filters.and(
        Filters.eq("eoriNumber", eori.value),
        Filters.eq("exportOperation.mrn", mrn.value),
        Document(s"""{
            |  "$$expr": {
            |    "$$let": {
            |      "vars": {
            |        "firstEventMatchingCorrelationId": {
            |          "$$first": {
            |            "$$filter": {
            |              "input": "$$metadata",
            |              "cond": {
            |                "$$eq": [ "$$$$this.correlationId", "${correlationId.value}" ]
            |              }
            |            }
            |          }
            |        }
            |      },
            |      "in": {
            |        "$$and": [
            |          { "$$eq": [ "$$$$firstEventMatchingCorrelationId.status", $awaitingStatus ]},
            |          { "$$eq": [ "$$$$firstEventMatchingCorrelationId.isPending", false ]}
            |        ]
            |      }
            |    }
            |  }
            |}""".stripMargin)
      )

    val update: Bson =
      Updates.pushEach(
        "metadata",
        PushOptions().sortDocument(Sorts.descending("dateUpdated", "dateCreated")),
        notificationEvent
      )

    retryOperation(
      operationName,
      context = Map(
        "eoriNumber"    -> eori.value,
        "mrn"           -> mrn.value,
        "correlationId" -> correlationId.value
      )
    ) {
      collection
        .updateOne(filter, update)
        .toFuture()
        .map(updateResult =>
          getUpdateStatus(
            updateResult,
            operationName,
            context = Map(
              "eoriNumber"    -> eori.value,
              "mrn"           -> mrn.value,
              "correlationId" -> correlationId.value
            )
          )(acknowledgedUpdateResult =>
            val matchedCount:  Long = acknowledgedUpdateResult.getMatchedCount
            val modifiedCount: Long = acknowledgedUpdateResult.getModifiedCount

            if matchedCount == 0 then
              Left(
                documentNotFound(
                  operationName = operationName,
                  context = Map(
                    "eoriNumber"    -> eori.value,
                    "mrn"           -> mrn.value,
                    "correlationId" -> correlationId.value
                  ),
                  details = s"No document found for EORI: ${eori.value}, MRN: ${mrn.value}, where" +
                    s" the most recent notification event with correlationId: ${correlationId.value} is diverted"
                )
              )
            else if modifiedCount == 0 then Right(SingleUpdateStatus.AlreadyUpToDate(operationName))
            else Right(SingleUpdateStatus.Updated(operationName))
          )
        )
    }
  end pushNotificationAfterDiversion

  def markNfrWarning2(
    submittedBefore: Instant
  ): EitherT[Future, MongoError, List[MongoAesIE507MessageNfrWarning]] =
    val operationName: String = "markNfrWarning2"

    val filter: Bson =
      Filters.and(
        Filters.lte("createdAt", submittedBefore),
        Filters.or(
          Filters.eq(NfrWarning2Field, false),
          Filters.exists(NfrWarning2Field, false)
        ),
        Filters.elemMatch(
          "metadata",
          Filters.eq("isPending", true)
        )
      )

    val batchId: String = UUID.randomUUID().toString

    retryOperation(
      operationName,
      context = Map.empty
    ) {
      collection
        .updateMany(
          filter,
          Updates.combine(
            Updates.set(NfrWarning2Field, true),
            Updates.set(BatchIdField, batchId)
          )
        )
        .toFuture()
        .flatMap(_ =>
          val pipeline: Seq[Bson] =
            Seq(
              Aggregates.filter(Filters.eq(BatchIdField, batchId)),
              Aggregates.project(MongoAesIE507MessageProjections.nfrWarningProjection)
            )

          collection
            .aggregate[MongoAesIE507MessageNfrWarning](pipeline)
            .toFuture()
            .map(markedMessages => Right(markedMessages.toList))
        )
    }
  end markNfrWarning2

  def getUnresolvedNotificationsMessages(
    lastUpdatedBefore: Instant
  ): EitherT[Future, MongoError, NonEmptyList[MongoAesIE507MessageUnresolvedNotifications]] =
    val operationName: String = "genUnresolvedNotificationsMessages"

    val pipeline: Seq[Bson] =
      Seq(
        Aggregates.filter(
          Filters.elemMatch(
            "metadata",
            Filters.and(
              Filters.eq("isPending", true),
              Filters.lte("dateUpdated", lastUpdatedBefore)
            )
          )
        ),
        Aggregates.project(
          MongoAesIE507MessageProjections.unresolvedNotificationsProjection(lastUpdatedBefore)
        )
      )

    retryOperation(
      operationName,
      context = Map.empty
    ) {
      collection
        .aggregate[MongoAesIE507MessageUnresolvedNotifications](pipeline)
        .toFuture()
        .map(messages =>
          NonEmptyList
            .fromList(messages.toList)
            .toRight(
              documentNotFound(
                operationName,
                context = Map.empty,
                details = "No unresolved notifications messages found"
              )
            )
        )
    }
  end getUnresolvedNotificationsMessages

  private def documentNotFound(
    operationName: String,
    context:       Map[String, String],
    details:       String
  ): MongoError =
    val ctx: String =
      if context.isEmpty then ""
      else context.map { case (key, value) => s"$key=$value" }.mkString(" ", " ", "")

    logger.info(
      s"Mongo document not found operation=$operationName$ctx"
    )

    MongoError.DocumentNotFound(details)

  private def getUpdateStatus(
    updateResult: UpdateResult,
    operation:    String,
    context:      Map[String, String]
  )(f: UpdateResult => Either[MongoError, SingleUpdateStatus]): Either[MongoError, SingleUpdateStatus] =
    if !updateResult.wasAcknowledged() then Left(writeUnacknowledgedError(operation, context))
    else f(updateResult)

  private def writeUnacknowledgedError(operation: String, context: Map[String, String]): MongoError =
    val contextString: String =
      if context.isEmpty then ""
      else context.map { case (k, v) => s"$k: $v" }.mkString(", ", ", ", "")

    logger.warn(
      s"Write was unacknowledged when attempting '$operation' operation. " +
        s"write concern: ${collection.writeConcern}$contextString]"
    )

    MongoError.WriteUnacknowledgedError

  private def retryOperation[R](
    operationName: String,
    context:       Map[String, String]
  )(
    op: => Future[Either[MongoError, R]]
  ): EitherT[Future, MongoError, R] =
    def attempt(): Future[Either[MongoError, R]] =
      op.recover { case MongoNonRetryable(me) =>
        val ctx: String =
          if context.isEmpty then ""
          else context.map { case (key, value) => s"$key=$value" }.mkString(" ", " ", "")

        logger.warn(
          s"$operationName failed with a non-retryable Mongo error$ctx",
          me
        )

        Left(MongoError.UnexpectedError(me))
      }

    EitherT(
      RetrySupport
        .retry(
          attempt = attempt,
          attempts = appConfig.mongoRetryAttempts
        )
        .recover { case NonFatal(ex) =>
          val ctx: String =
            if context.isEmpty then ""
            else context.map { case (k, v) => s"$k=$v" }.mkString(" ", " ", "")

          logger.warn(
            s"$operationName failed after ${appConfig.mongoRetryAttempts + 1} attempts$ctx",
            ex
          )

          Left(MongoError.UnexpectedError(ex))
        }
    )

  private object MongoNonRetryable:
    def unapply(t: Throwable): Option[Throwable] =
      t match
        case _:  MongoTimeoutException                                           => None
        case _:  MongoSocketException                                            => None
        case _:  MongoNotPrimaryException                                        => None
        case me: MongoException if me.hasErrorLabel("RetryableWriteError")       => None
        case me: MongoException if me.hasErrorLabel("TransientTransactionError") => None
        case _ => Some(t)
