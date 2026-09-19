package org.wirca.arca.rca

enum class CommentType(val value: Int, val text: String) {
    NEUTRAL(1, "Neutral"),
    NEGATIVE(2, "Negative"),
    POSITIVE(3, "Positive"),
}
