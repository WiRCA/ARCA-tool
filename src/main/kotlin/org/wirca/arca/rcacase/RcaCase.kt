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

package org.wirca.arca.rcacase

import jakarta.persistence.Basic
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.OneToMany
import jakarta.persistence.OneToOne
import jakarta.persistence.OrderBy
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import org.wirca.arca.cause.Cause
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "rcacase")
class RcaCase(
    @Id
    @GeneratedValue
    var id: Long? = null,

    @Column(name = "name", length = 255, nullable = false)
    var caseName: String = "",

    @Basic
    var URLHash: String = UUID.randomUUID().toString(),

    var importId: Long? = null,

    @Convert(converter = RcaCaseTypeConverter::class)
    var caseTypeValue: RcaCaseType = RcaCaseType.OTHER,

    @Column(nullable = false, columnDefinition = "text")
    var caseGoals: String = "",

    @Convert(converter = CompanySizeConverter::class)
    var companySizeValue: CompanySize = CompanySize.MORE,

    @Column(nullable = false, columnDefinition = "text")
    var description: String = "",
    var isMultinational: Boolean = false,

    @Column(length = 255)
    var companyName: String = "",

    @Column(nullable = false, columnDefinition = "text")
    var companyProducts: String = "",

    var isCasePublic: Boolean = false,

    /** Whether anonymous visitors may change the cause graph of this case when it is public. */
    var anonymousEditing: Boolean = false,
    var ownerId: Long = 0L,

    @OneToOne(cascade = [CascadeType.ALL], optional = true)
    @JoinColumn(name = "problemId")
    var problem: Cause? = null,

    @OneToMany(mappedBy = "rcaCase", cascade = [CascadeType.ALL])
    @OrderBy("id ASC")
    var causes: MutableSet<Cause> = linkedSetOf(),

    @Column(name = "created", nullable = false)
    var created: LocalDateTime? = null,

    @Column(name = "updated", nullable = false)
    var updated: LocalDateTime = LocalDateTime.now(),
) {

    @PrePersist
    @PreUpdate
    fun touch() {
        val now = LocalDateTime.now()
        updated = now
        if (created == null) {
            created = now
        }
    }

    fun deleteCause(cause: Cause) {
        if (cause == problem) {
            return
        }
        causes.remove(cause)
        cause.rcaCase = null
    }

    fun getCauseNamesForClassification(classificationId: Long): List<Cause> =
        causes.filter { cause ->
            cause.classifications.any { pair -> pair.parent.id == classificationId }
        }.toList()

    override fun toString(): String = "$caseName (id: $id)"
}
