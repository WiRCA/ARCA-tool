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

package org.wirca.arca.rca

import jakarta.persistence.CascadeType
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.OrderBy
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "cause")
class Cause(
    @Id
    @GeneratedValue
    var id: Long? = null,

    var name: String = "",

    @ManyToMany(cascade = [CascadeType.REMOVE], fetch = FetchType.EAGER)
    var classifications: MutableSet<ClassificationPair> = linkedSetOf(),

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

    override fun toString(): String = "$name (id: $id, rca case: $rcaCase)"
}
