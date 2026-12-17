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

package uk.gov.hmrc.automatedexportsystem.controllers

import play.api.mvc.{Action, AnyContent, ControllerComponents}
import uk.gov.hmrc.automatedexportsystem.errors.ResponseCode
import uk.gov.hmrc.automatedexportsystem.models.responses.{GlcCodeListEntrySummary, GlcCodeListEntrySummaryList}
import uk.gov.hmrc.automatedexportsystem.services.GlcCodeListService
import uk.gov.hmrc.automatedexportsystem.xml.RootedXmlWriter.toXmlRoot
import uk.gov.hmrc.play.bootstrap.backend.controller.BackendController

import javax.inject.{Inject, Singleton}

@Singleton
class GlcCodeListController @Inject() (
  cc:                 ControllerComponents,
  glcCodeListService: GlcCodeListService
) extends BackendController(cc):
  def glcList: Action[AnyContent] =
    Action {
      val glcEntrySummaries: List[GlcCodeListEntrySummary] =
        glcCodeListService.getGlcEntries
          .map(GlcCodeListEntrySummary.fromGlcCodeListEntry)
          .toList

      Status(ResponseCode.Ok.status)(GlcCodeListEntrySummaryList(glcEntrySummaries).toXmlRoot)
    }
