package ru.subtrack.app.model

object DeepLinks {
    const val SCHEME = "subtrack"

    fun subscriptionUri(subscriptionId: String): String = "$SCHEME://subscription/$subscriptionId"
}
