package org.wirca.arca.rcacase

data class RcaCaseForm(
    var caseName: String = "",
    var problemName: String = "",
    var description: String = "",
    var companyName: String = "",
    var caseGoals: String = "",
    var companyProducts: String = "",
    var isMultinational: Boolean = false,
    var caseType: RcaCaseType? = RcaCaseType.OTHER,
    var companySize: CompanySize? = CompanySize.MORE,
    var isCasePublic: Boolean = false,
    var anonymousEditing: Boolean = false,
    /** The case whose classifications are copied to the new case. */
    var importId: Long? = null,
)
