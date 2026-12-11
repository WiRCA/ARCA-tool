package org.wirca.arca.cause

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

    @Column(name = "comment", nullable = false, columnDefinition = "text")
    var comment: String,

    @Column(name = "tag", nullable = false)
    var commentType: Int = CommentType.NEUTRAL.value,

    @Column(name = "created")
    var created: LocalDateTime? = null,

    @Column(name = "updated")
    var updated: LocalDateTime? = null,
) {
    fun getType(): CommentType =
        CommentType.entries.firstOrNull { it.value == commentType } ?: CommentType.NEUTRAL
}
