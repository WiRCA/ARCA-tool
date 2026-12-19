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

package org.wirca.arca.classification

import jakarta.persistence.Basic
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import org.wirca.arca.cause.Cause
import org.wirca.arca.rcacase.RcaCase
import java.time.LocalDateTime

@Entity
@Table(name = "classification")
class Classification(
    @Id
    @GeneratedValue
    var id: Long? = null,

    var name: String,
    var explanation: String,
    var abbreviation: String,

    @ManyToOne(cascade = [CascadeType.PERSIST])
    @JoinColumn(name = "rcaCaseId")
    var rcaCase: RcaCase,

    var creatorId: Long,

    @Column(name = "updated", nullable = false)
    var updated: LocalDateTime = LocalDateTime.now(),

    @Basic
    var classificationDimension: Int,

    @ManyToOne
    var cause: Cause? = null,
) {

    @PrePersist
    fun onCreate() {
        updated = LocalDateTime.now()
        rcaCase.updated = updated
    }

    @PreUpdate
    fun onUpdate() {
        updated = LocalDateTime.now()
        rcaCase.updated = updated
    }
}
