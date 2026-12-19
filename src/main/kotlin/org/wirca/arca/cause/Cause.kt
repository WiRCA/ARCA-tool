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

package org.wirca.arca.cause

import jakarta.persistence.CascadeType
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.JoinTable
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import org.wirca.arca.classification.ClassificationPair
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.user.User
import java.time.LocalDateTime

@Entity
@Table(name = "cause")
class Cause(
    @Id
    @GeneratedValue
    var id: Long? = null,

    var name: String = "",

    @ManyToMany(cascade = [CascadeType.REMOVE], fetch = FetchType.EAGER)
    @JoinTable(
        name = "cause_classificationpair",
        joinColumns = [JoinColumn(name = "cause_id")],
        inverseJoinColumns = [JoinColumn(name = "classifications_id")],
    )
    @OrderBy("id ASC")
    var classifications: MutableSet<ClassificationPair> = linkedSetOf(),

    @OneToMany(mappedBy = "causeTo", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id ASC")
    var causeRelations: MutableSet<Relation> = linkedSetOf(),

    @OneToMany(mappedBy = "causeFrom", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id ASC")
    var effectRelations: MutableSet<Relation> = linkedSetOf(),

    @ManyToOne(cascade = [CascadeType.PERSIST])
    @JoinColumn(name = "rcaCaseId")
    var rcaCase: RcaCase? = null,

    var creatorId: Long = 0L,

    @Column(name = "updated", nullable = false)
    var updated: LocalDateTime = LocalDateTime.now(),

    var statusValue: Int = StatusOfCause.DETECTED.value,
    var xCoordinate: Int = 100,
    var yCoordinate: Int = 100,

    @ElementCollection
    @CollectionTable(name = "causelikes", joinColumns = [JoinColumn(name = "causeId", nullable = false)])
    @Column(name = "userId", nullable = false)
    var likes: MutableList<Long> = mutableListOf(),

    @OneToMany(mappedBy = "cause", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id ASC")
    var corrections: MutableList<Correction> = mutableListOf(),
) {

    @PrePersist
    @PreUpdate
    fun touch() {
        updated = LocalDateTime.now()
        rcaCase?.updated = updated
    }

    fun getStatus(): StatusOfCause =
        StatusOfCause.entries.firstOrNull { it.value == statusValue } ?: StatusOfCause.DETECTED

    fun setStatus(status: StatusOfCause) {
        statusValue = status.value
    }

    fun replaceClassifications(classifications: Set<ClassificationPair>) {
        this.classifications.clear()
        this.classifications.addAll(classifications.sortedWith(classificationPairComparator))
    }

    fun addCause(name: String, creator: User?): Cause {
        val newCause = Cause(
            name = name,
            rcaCase = rcaCase,
            creatorId = creator?.id ?: 0L,
        )
        addCause(newCause)
        rcaCase?.causes?.add(newCause)
        return newCause
    }

    fun orderedClassifications(): List<ClassificationPair> =
        classifications.sortedWith(classificationPairComparator)

    fun addCause(cause: Cause): Cause {
        require(cause !== this) { "A cause cannot be related to itself" }
        val relation = Relation(causeFrom = cause, causeTo = this)
        causeRelations.add(relation)
        cause.effectRelations.add(relation)
        if (cause.rcaCase == null) {
            cause.rcaCase = rcaCase
        }
        rcaCase?.causes?.add(cause)
        return cause
    }

    fun deleteCause() {
        causeRelations.toList().forEach { it.detach() }
        effectRelations.toList().forEach { it.detach() }
        causeRelations.clear()
        effectRelations.clear()
    }

    fun getCauses(): Set<Cause> =
        causeRelations
            .sortedWith(relationComparator)
            .map { it.causeFrom }
            .filter { it.isChildOf(this) }
            .toCollection(linkedSetOf())

    fun getAllRelatedCauses(): Set<Cause> {
        val related = linkedSetOf<Cause>()
        related.addAll(getCauses())
        getParents()?.let(related::addAll)
        rcaCase?.problem?.let(related::add)
        return related
    }

    fun getRelations(): Set<Cause> =
        effectRelations
            .sortedWith(relationComparator)
            .map { it.causeTo }
            .filterNot { isChildOf(it) }
            .toCollection(linkedSetOf())

    fun getParent(): Cause? =
        getParents()?.firstOrNull()

    fun getParents(): Set<Cause>? {
        if (this == rcaCase?.problem) {
            return null
        }
        return effectRelations
            .sortedWith(relationComparator)
            .map { it.causeTo }
            .toCollection(linkedSetOf())
            .ifEmpty { null }
    }

    fun isChildOf(cause: Cause): Boolean =
        getParents()?.contains(cause) == true

    override fun toString(): String = "$name (id: $id, rca case: $rcaCase)"

    companion object {
        private val relationComparator = compareBy<Relation>({ it.id == null }, { it.id ?: Long.MAX_VALUE })
        private val classificationPairComparator =
            compareBy<ClassificationPair>({ it.id == null }, { it.id ?: Long.MAX_VALUE })
    }
}
