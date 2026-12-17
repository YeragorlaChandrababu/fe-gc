package com.fegc.gullycricket.domain.model

data class Account(
    val id: String,
    val email: String?,
    val displayName: String? = null
)
