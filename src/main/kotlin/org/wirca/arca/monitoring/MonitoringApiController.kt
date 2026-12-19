/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.monitoring

import org.springframework.context.MessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.MonitoringApi
import org.wirca.arca.api.model.CauseStatusChange
import org.wirca.arca.api.model.CorrectionStatusChange
import org.wirca.arca.api.model.MonitoredCause
import org.wirca.arca.api.model.MonitoredCorrection
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection
import org.wirca.arca.classification.ClassificationRelationMapData
import org.wirca.arca.classification.ClassificationTableData
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.UserRepository

@RestController
class MonitoringApiController(
    private val monitoringRepository: MonitoringRepository,
    private val monitoredCases: MonitoredCases,
    private val rcaCaseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val messageSource: MessageSource,
) : MonitoringApi {
    override fun listMonitoredCauses(cases: List<Long>?, statuses: List<StatusOfCause>?): List<MonitoredCause> {
        val userId = userRepository.currentUser()?.id
        return monitoringRepository.findCauses(monitoredCases.ids(cases.orEmpty()), statuses.orEmpty(), userId).map {
            MonitoredCause(
                id = it.id,
                name = it.name,
                caseName = it.caseName,
                status = it.status,
                likeCount = it.likes,
                hasLiked = it.hasLiked,
                isOwner = it.ownerId == userId,
                correctionCount = it.correctionCount,
            )
        }
    }

    override fun listMonitoredCorrections(cases: List<Long>?, statuses: List<StatusOfCorrection>?): List<MonitoredCorrection> {
        val userId = userRepository.currentUser()?.id
        return monitoringRepository.findCorrections(monitoredCases.ids(cases.orEmpty()), statuses.orEmpty(), userId).map {
            MonitoredCorrection(
                id = it.id,
                causeId = it.causeId,
                name = it.name,
                description = it.description,
                caseName = it.caseName,
                status = it.status,
                likeCount = it.likes,
                hasLiked = it.hasLiked,
                isOwner = it.ownerId == userId,
            )
        }
    }

    override fun getMonitoringDimensionDiagram(cases: List<Long>?): ClassificationRelationMapData =
        ClassificationRelationMapData.fromCases(selectedCases(cases))

    override fun getMonitoringClassificationTable(cases: List<Long>?): ClassificationTableData =
        ClassificationTableData.fromCases(
            selectedCases(cases),
            messageSource.getMessage("classificationTablePage.total", null, LocaleContextHolder.getLocale()),
        )

    override fun setCauseStatus(causeId: Long, causeStatusChange: CauseStatusChange) {
        if (monitoringRepository.updateCauseStatus(causeId, causeStatusChange.status, requireUserId()) == 0) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can change the status")
        }
    }

    override fun setCorrectionStatus(correctionId: Long, correctionStatusChange: CorrectionStatusChange) {
        if (monitoringRepository.updateCorrectionStatus(correctionId, correctionStatusChange.status, requireUserId()) == 0) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can change the status")
        }
    }

    private fun requireUserId(): Long =
        userRepository.currentUser()?.id
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")

    private fun selectedCases(cases: List<Long>?): List<RcaCase> =
        monitoredCases.ids(cases.orEmpty()).mapNotNull(rcaCaseRepository::findById)
}
