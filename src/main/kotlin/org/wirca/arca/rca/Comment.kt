package org.wirca.arca.rca

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "correctioncomments")
class Comment(
    @Id
    @GeneratedValue
    var id: Long? = null,

    @ManyToOne
    @JoinColumn(name = "correctionId", nullable = false)
    var correction: Correction,

    @Column(name = "userId", nullable = false)
    var creatorId: Long,

    @Column(nullable = false)
    var comment: String,

    @Column(name = "tag")
    var commentType: Int = CommentType.NEUTRAL.value,

    var created: LocalDateTime? = null,
    var updated: LocalDateTime? = null,
) {
    fun getType(): CommentType =
        CommentType.entries.firstOrNull { it.value == commentType } ?: CommentType.NEUTRAL
}
