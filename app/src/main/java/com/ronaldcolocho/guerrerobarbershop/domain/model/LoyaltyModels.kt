package com.ronaldcolocho.guerrerobarbershop.domain.model

data class LoyaltyAccount(
    val clientId: String = "",
    val qrToken: String = "",
    val completedVisits: Int = 0,
    val requiredVisits: Int = 7,
    val activeCycleId: String? = null,
    val availableRewardId: String? = null,
    val lastVisitAtMillis: Long? = null,
    val rewardPercent: Int? = null
)

data class LoyaltyTransaction(
    val id: String,
    val type: String,
    val visits: Int,
    val serviceName: String? = null,
    val barberName: String? = null,
    val createdAtMillis: Long? = null,
    val rewardId: String? = null
)

data class LoyaltyReward(
    val id: String,
    val status: String,
    val discountPercent: Int = 50,
    val createdAtMillis: Long? = null,
    val title: String = "Corte Gratis"
)

data class LoyaltyClientPreview(
    val clientId: String,
    val name: String,
    val progress: Int,
    val requiredVisits: Int = 7,
    val availableRewards: List<LoyaltyReward> = emptyList(),
    val alreadyRegisteredToday: Boolean = false,
    val lastVisitMillis: Long? = null
)
