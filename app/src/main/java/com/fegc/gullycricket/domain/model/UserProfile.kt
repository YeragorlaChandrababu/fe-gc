package com.fegc.gullycricket.domain.model

data class UserProfile(
    val userId: String,
    val displayName: String,
    val email: String?,
    val photoUrl: String?
)

fun validateDisplayName(value: String): String {
    val normalized = value.trim().replace(Regex("\\s+"), " ")
    require(normalized.isNotBlank()) { "Enter your display name" }
    require(normalized.length <= 60) { "Display name must be 60 characters or fewer" }
    return normalized
}
