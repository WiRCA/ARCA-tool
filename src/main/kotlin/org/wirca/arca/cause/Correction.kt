package org.wirca.arca.cause

import jakarta.persistence.CascadeType
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table

@Entity
@Table(name = "correction")
class Correction(
    @Id
    @GeneratedValue
    var id: Long? = null,

    @Column(nullable = false)
    var name: String = "",

    @Column(nullable = false, columnDefinition = "text")
    var description: String = "",

    @Column(nullable = false)
    var statusValue: Int = StatusOfCorrection.IDEA.value,

    @ManyToOne
    @JoinColumn(name = "causeId", nullable = false)
    var cause: Cause,

    @OneToMany(mappedBy = "correction", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id ASC")
    var comments: MutableList<Comment> = mutableListOf(),

    @ElementCollection
    @CollectionTable(name = "correctionlikes", joinColumns = [JoinColumn(name = "correctionId", nullable = false)])
    @Column(name = "userId", nullable = false)
    var likes: MutableList<Long> = mutableListOf(),
) {
    fun getStatus(): StatusOfCorrection =
        StatusOfCorrection.entries.firstOrNull { it.value == statusValue } ?: StatusOfCorrection.IDEA

    fun setStatus(status: StatusOfCorrection) {
        statusValue = status.value
    }
}
