package org.wirca.arca.cause

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@Entity
@Table(name = "relation")
class Relation(
    @Id
    @GeneratedValue
    var id: Long? = null,

    @ManyToOne
    @JoinColumn(name = "causeFrom", nullable = false)
    var causeFrom: Cause,

    @ManyToOne
    @JoinColumn(name = "causeTo", nullable = false)
    var causeTo: Cause,
) {

    fun detach() {
        causeTo.causeRelations.remove(this)
        causeFrom.effectRelations.remove(this)
    }

    override fun toString(): String = "${causeFrom.id}->${causeTo.id}"
}
