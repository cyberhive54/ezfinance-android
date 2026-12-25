package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubscriptionRow(
    val id: String,
    @SerialName("user_id") val userId: String = "",
    val name: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String = "USD",
    @SerialName("billing_cycle") val billingCycle: String = "monthly", // weekly | monthly | quarterly | yearly
    @SerialName("next_renewal_date") val nextRenewalDate: String,
    val status: String = "active", // active | paused | cancelled
    @SerialName("wallet_id") val walletId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("reminder_days_before") val reminderDaysBefore: Int = 3,
    val notes: String? = null,
    @SerialName("last_paid_date") val lastPaidDate: String? = null,
    val color: String? = null,
    val icon: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

data class SubscriptionInsert(
    val userId: String,
    val name: String,
    val amount: Double,
    val currency: String,
    val billingCycle: String,
    val nextRenewalDate: String,
    val status: String = "active",
    val walletId: String? = null,
    val categoryId: String? = null,
    val reminderDaysBefore: Int = 3,
    val notes: String? = null,
    val color: String? = null,
    val icon: String? = null,
)

data class SubscriptionUpdate(
    val name: String,
    val amount: Double,
    val currency: String,
    val billingCycle: String,
    val nextRenewalDate: String,
    val status: String,
    val walletId: String? = null,
    val categoryId: String? = null,
    val reminderDaysBefore: Int = 3,
    val notes: String? = null,
    val lastPaidDate: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val updatedAt: String,
)
