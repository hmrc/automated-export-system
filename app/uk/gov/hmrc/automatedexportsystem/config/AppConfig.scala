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

package uk.gov.hmrc.automatedexportsystem.config

import play.api.Configuration

import javax.inject.{Inject, Singleton}
import scala.concurrent.duration.FiniteDuration

@Singleton
class AppConfig @Inject() (config: Configuration):
  lazy val appName: String = config.get[String]("appName")

  lazy val documentTtl: Long = config.get[Long]("mongodb.timeToLiveInSeconds")

  lazy val replaceIndexes: Boolean = config.get[Boolean]("mongodb.replaceIndexes")

  lazy val mongoRetryAttempts: Int = config.get[Int]("mongodb.retryAttempts")

  lazy val notificationToken: String = config.get[String]("microservice.services.notification.bearerToken")

  lazy val eisToken: String = config.get[String]("microservice.services.eis.bearerToken")

  lazy val unresolvedNotificationsSchedulerInterval: FiniteDuration =
    config.get[FiniteDuration]("scheduler.unresolvedNotifications.intervalInSeconds")

  lazy val unresolvedNotificationsDocumentMaxPendingTime: FiniteDuration =
    config.get[FiniteDuration]("scheduler.unresolvedNotifications.documentMaxPendingTimeInSeconds")

  lazy val unresolvedNotificationsNfrWarning2MaxWaitTime: FiniteDuration =
    config.get[FiniteDuration](
      "scheduler.unresolvedNotifications.nfrWarning2MaxWaitTimeInSeconds"
    )

  lazy val csvLoaderStartupLoadTimeInSecondsGlcCodeList: FiniteDuration =
    config.get[FiniteDuration]("csvLoader.startup.loadTimeInSeconds.glcCodeList")

  lazy val auditingEnabled: Boolean = config.get("auditing.enabled")
