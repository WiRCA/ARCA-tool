package org.wirca.arca.user

data class UserRegistrationForm(
    var name: String = "",
    var email: String = "",
    var password: String = "",
    var passwordConfirmation: String = "",
    var invitationId: Long? = null,
    var rcaCaseId: Long? = null,
    var inviteHash: String = "",
)
