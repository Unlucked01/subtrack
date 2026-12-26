package ru.subtrack.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object Dashboard

@Serializable
data class SubscriptionDetails(val subscriptionId: String)

@Serializable
data class SubscriptionEditor(val subscriptionId: String? = null)

@Serializable
data object Settings
