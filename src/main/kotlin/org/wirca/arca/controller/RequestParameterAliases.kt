package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

internal fun resolveParameterAlias(
    primaryName: String,
    primaryValue: Long?,
    legacyName: String,
    legacyValue: Long?,
): Long {
    if (primaryValue != null && legacyValue != null && primaryValue != legacyValue) {
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Conflicting $primaryName and $legacyName parameters")
    }
    return primaryValue ?: legacyValue
    ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required parameter: $primaryName or $legacyName")
}

internal fun resolveParameterAlias(
    primaryName: String,
    primaryValue: String?,
    legacyName: String,
    legacyValue: String?,
): String {
    if (primaryValue != null && legacyValue != null && primaryValue != legacyValue) {
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Conflicting $primaryName and $legacyName parameters")
    }
    return primaryValue ?: legacyValue
    ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required parameter: $primaryName or $legacyName")
}
