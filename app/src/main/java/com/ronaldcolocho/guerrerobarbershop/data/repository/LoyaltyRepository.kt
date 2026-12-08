package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyAccount
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyClientPreview
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyReward
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class LoyaltyState(
    val loading: Boolean = true,
    val account: LoyaltyAccount? = null,
    val transactions: List<LoyaltyTransaction> = emptyList(),
    val rewards: List<LoyaltyReward> = emptyList(),
    val error: String? = null,
    val preparedQrToken: String? = null
) {
    val qrToken: String? get() = account?.qrToken?.takeIf { it.isNotBlank() } ?: preparedQrToken
}

data class VerifiedScan(
    val id: String,
    val clientName: String,
    val serviceName: String?,
    val redeemed: Boolean,
    val createdAt: Long?
)

data class VerifiedScanPage(val scans: List<VerifiedScan>, val next: DocumentSnapshot?)

internal class VisitAlreadyRegistered(val lastVisitMillis: Long) : IllegalStateException("Visita ya registrada hoy.")

/** Client reads are live; staff mutations are Firestore transactions guarded by Security Rules. */
@Singleton
class LoyaltyRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    private val programRef
        get() = firestore.collection("loyaltyPrograms").document("default")
    private val _state = MutableStateFlow(LoyaltyState())
    val state: StateFlow<LoyaltyState> = _state.asStateFlow()
    private var accountListener: ListenerRegistration? = null
    private var transactionListener: ListenerRegistration? = null
    private var rewardListener: ListenerRegistration? = null
    private var activeUid: String? = null
    private val accountCreationMutex = Mutex()

    init {
        auth.addAuthStateListener { observe(it.currentUser?.uid) }
        observe(auth.currentUser?.uid)
    }

    /** A QR belongs only to a CLIENT account; the mutex avoids duplicate transactions. */
    suspend fun ensureAccount(): Result<String> = accountCreationMutex.withLock {
        try {
            val current = auth.currentUser ?: return@withLock Result.failure(Exception("Inicia sesión para usar Lealtad."))
            if (activeUid == current.uid) {
                _state.value.qrToken?.let { return@withLock Result.success(it) }
            }
            val client = firestore.collection("users").document(current.uid).get().await()
            if (client.getString("role")?.trim()?.lowercase() != "client") {
                return@withLock Result.failure(Exception("El QR de Lealtad solo está disponible para cuentas CLIENT."))
            }

            val accountRef = firestore.collection("loyaltyAccounts").document(current.uid)
            val cycleId = "cycle_${UUID.randomUUID()}"
            val token = secureToken()
            val value = firestore.runTransaction { tx ->
                val account = tx.get(accountRef)
                if (account.exists()) return@runTransaction account.getString("qrToken").orEmpty()

                val program = tx.get(programRef)
                val required = (program.getLong("requiredVisits") ?: DEFAULT_REQUIRED_VISITS).toInt()
                val reward = (program.getLong("rewardPercent") ?: DEFAULT_REWARD_PERCENT).toInt()
                if (!program.exists()) tx.set(programRef, defaultProgram())
                val name = client.getString("name") ?: current.displayName.orEmpty()
                tx.set(
                    accountRef,
                    mapOf(
                        "clientId" to current.uid,
                        "clientName" to name,
                        "qrToken" to token,
                        "completedVisits" to 0,
                        "requiredVisits" to required,
                        "rewardPercent" to reward,
                        "activeCycleId" to cycleId,
                        "availableRewardId" to null,
                        "lastVisitAt" to null,
                        "lastVisitBy" to null,
                        "lastTransactionId" to null,
                        "lastRedemptionId" to null,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    accountRef.collection("cycles").document(cycleId),
                    mapOf(
                        "cycleId" to cycleId,
                        "clientId" to current.uid,
                        "status" to "ACTIVE",
                        "completedVisits" to 0,
                        "requiredVisits" to required,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                token
            }.await()
            if (value.isBlank()) {
                return@withLock Result.failure(Exception("No se encontró un QR válido para esta cuenta. Contacta a la barbería."))
            }
            if (activeUid == current.uid && auth.currentUser?.uid == current.uid) {
                _state.value = _state.value.copy(preparedQrToken = value)
            }
            Result.success(value)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "No se pudo preparar tu QR."))
        }
    }

    suspend fun lookup(token: String): Result<LoyaltyClientPreview> {
        return try {
            val found = firestore.collection("loyaltyAccounts").whereEqualTo("qrToken", normalizeToken(token)).limit(1).get(Source.SERVER).await()
            val account = found.documents.firstOrNull() ?: return Result.failure(Exception("No encontramos un cliente para este QR."))
            val lastVisitMillis = account.getTimestamp("lastVisitAt")?.toDate()?.time
            val alreadyRegistered = isRegisteredToday(lastVisitMillis)
            val reward = account.getString("availableRewardId")?.let { rewardId ->
                val snapshot = account.reference.collection("rewards").document(rewardId).get(Source.SERVER).await()
                check(snapshot.getString("status") == "AVAILABLE") { "El premio ya no está disponible. Vuelve a escanear el QR." }
                LoyaltyReward(
                    id = rewardId,
                    status = "AVAILABLE",
                    discountPercent = (snapshot.getLong("discountPercent") ?: DEFAULT_REWARD_PERCENT).toInt(),
                    createdAtMillis = snapshot.getTimestamp("createdAt")?.toDate()?.time,
                    title = snapshot.getString("title") ?: "Recompensa de Lealtad"
                )
            }
            Result.success(
                LoyaltyClientPreview(
                    clientId = account.id,
                    name = account.getString("clientName") ?: "Cliente",
                    progress = (account.getLong("completedVisits") ?: 0).toInt(),
                    requiredVisits = (account.getLong("requiredVisits") ?: DEFAULT_REQUIRED_VISITS).toInt(),
                    availableRewards = listOfNotNull(reward),
                    alreadyRegisteredToday = alreadyRegistered,
                    lastVisitMillis = lastVisitMillis
                )
            )
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "No se pudo validar el QR."))
        }
    }

    suspend fun verifiedScans(uid: String, after: DocumentSnapshot?): VerifiedScanPage {
        check(auth.currentUser?.uid == uid) { "La sesión cambió." }
        var query = firestore.collectionGroup("transactions")
            .whereEqualTo("barberId", uid)
            .whereIn("type", listOf("EARN", "REWARD_REDEEMED"))
            .whereEqualTo("source", "QR_SCAN")
            .orderBy("createdAt", Query.Direction.DESCENDING)
        if (after != null) query = query.startAfter(after)
        val documents = query.limit(25).get(Source.SERVER).await().documents
        check(auth.currentUser?.uid == uid) { "La sesión cambió." }
        return VerifiedScanPage(
            scans = documents.mapNotNull { snapshot ->
                val path = snapshot.reference.path.split('/')
                if (path.size != 4 || path.first() != "loyaltyAccounts") return@mapNotNull null
                VerifiedScan(
                    snapshot.reference.path,
                    snapshot.getString("clientName")?.takeIf { it.isNotBlank() } ?: "Cliente",
                    snapshot.getString("serviceName")?.takeIf { it.isNotBlank() },
                    snapshot.getString("type") == "REWARD_REDEEMED",
                    snapshot.getTimestamp("createdAt")?.toDate()?.time
                )
            },
            next = documents.lastOrNull().takeIf { documents.size == 25 }
        )
    }

    suspend fun registerVisit(token: String, serviceId: String): Result<LoyaltyClientPreview> {
        return try {
            val staff = auth.currentUser ?: return Result.failure(Exception("Inicia sesión para continuar."))
            val lookup = firestore.collection("loyaltyAccounts").whereEqualTo("qrToken", normalizeToken(token)).limit(1).get().await()
            val accountDoc = lookup.documents.firstOrNull() ?: return Result.failure(Exception("No encontramos un cliente para este QR."))
            val accountRef = accountDoc.reference

            val lastVisitMillis = accountDoc.getTimestamp("lastVisitAt")?.toDate()?.time
            if (lastVisitMillis != null && isRegisteredToday(lastVisitMillis)) {
                return Result.failure(VisitAlreadyRegistered(lastVisitMillis))
            }

            val transactionId = "earn_${UUID.randomUUID()}"
            val unlockId = "unlock_${UUID.randomUUID()}"
            val rewardId = "reward_${UUID.randomUUID()}"

            val result = firestore.runTransaction { tx ->
                val account = tx.get(accountRef)
                val service = tx.get(firestore.collection("services").document(serviceId))
                val program = tx.get(programRef)
                if (program.getBoolean("active") != true) throw IllegalStateException("El programa de Lealtad no está activo.")
                if (!account.exists() || !service.exists() || service.getBoolean("active") != true) {
                    throw IllegalStateException("El servicio seleccionado no está disponible.")
                }

                val txLastVisitMillis = account.getTimestamp("lastVisitAt")?.toDate()?.time
                if (txLastVisitMillis != null && isRegisteredToday(txLastVisitMillis)) {
                    throw VisitAlreadyRegistered(txLastVisitMillis)
                }

                val required = (program.getLong("requiredVisits") ?: account.getLong("requiredVisits") ?: DEFAULT_REQUIRED_VISITS).toInt()
                val discount = (program.getLong("rewardPercent") ?: account.getLong("rewardPercent") ?: DEFAULT_REWARD_PERCENT).toInt()
                val progress = (account.getLong("completedVisits") ?: 0).toInt()
                if (progress >= required || account.getString("availableRewardId") != null) {
                    throw IllegalStateException("El cliente ya tiene un Corte Gratis pendiente de canje.")
                }

                val next = progress + 1
                val clientId = account.id
                val cycleId = account.getString("activeCycleId") ?: throw IllegalStateException("Ciclo de Lealtad inválido.")
                val staffName = staff.displayName ?: "Personal"
                val clientName = account.getString("clientName") ?: "Cliente"

                tx.set(
                    accountRef.collection("transactions").document(transactionId),
                    mapOf(
                        "transactionId" to transactionId,
                        "clientId" to clientId,
                        "clientName" to clientName,
                        "barberId" to staff.uid,
                        "barberName" to staffName,
                        "barberRole" to "BARBER",
                        "serviceId" to serviceId,
                        "serviceName" to (service.getString("name") ?: "Servicio"),
                        "type" to "EARN",
                        "visits" to 1,
                        "loyaltyCycleId" to cycleId,
                        "source" to "QR_SCAN",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val update = mutableMapOf<String, Any?>(
                    "completedVisits" to next,
                    "requiredVisits" to required,
                    "rewardPercent" to discount,
                    "lastVisitAt" to FieldValue.serverTimestamp(),
                    "lastVisitBy" to staff.uid,
                    "lastTransactionId" to transactionId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                val reward = if (next == required) {
                    val title = if (discount == 100) "Corte Gratis" else "$discount% de descuento"
                    update["availableRewardId"] = rewardId
                    update["activeCycleId"] = null
                    tx.update(
                        accountRef.collection("cycles").document(cycleId),
                        mapOf(
                            "status" to "COMPLETED",
                            "completedVisits" to next,
                            "completedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        accountRef.collection("rewards").document(rewardId),
                        mapOf(
                            "rewardId" to rewardId,
                            "clientId" to clientId,
                            "status" to "AVAILABLE",
                            "discountPercent" to discount,
                            "title" to title,
                            "loyaltyCycleId" to cycleId,
                            "unlockedByTransactionId" to transactionId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        accountRef.collection("transactions").document(unlockId),
                        mapOf(
                            "transactionId" to unlockId,
                            "clientId" to clientId,
                            "clientName" to clientName,
                            "type" to "REWARD_UNLOCKED",
                            "visits" to 0,
                            "loyaltyCycleId" to cycleId,
                            "rewardId" to rewardId,
                            "serviceName" to title,
                            "source" to "SYSTEM",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    LoyaltyReward(rewardId, "AVAILABLE", discount, title = title)
                } else null

                tx.update(accountRef, update)
                if (next < required) {
                    tx.update(
                        accountRef.collection("cycles").document(cycleId),
                        mapOf(
                            "completedVisits" to next,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                LoyaltyClientPreview(
                    clientId = clientId,
                    name = clientName,
                    progress = next,
                    requiredVisits = required,
                    availableRewards = listOfNotNull(reward),
                    alreadyRegisteredToday = true,
                    lastVisitMillis = System.currentTimeMillis()
                )
            }.await()
            Result.success(result)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (e: Exception) {
            val duplicate = (e as? VisitAlreadyRegistered) ?: (e.cause as? VisitAlreadyRegistered)
            if (duplicate != null) return Result.failure(duplicate)
            val raw = e.message.orEmpty()
            val friendlyMessage = when {
                raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                    "No se pudo registrar la visita. Vuelve a escanear el QR para comprobar si ya se registró hoy."
                else -> e.message ?: "No se pudo registrar la visita."
            }
            Result.failure(Exception(friendlyMessage))
        }
    }

    suspend fun redeem(clientId: String, rewardId: String, token: String): Result<Int> {
        return try {
            val staff = auth.currentUser ?: return Result.failure(Exception("Inicia sesión para continuar."))
            val accountRef = firestore.collection("loyaltyAccounts").document(clientId)
            val cycleId = "cycle_${UUID.randomUUID()}"
            val transactionId = "redeem_${UUID.randomUUID()}"
            val requiredVisits = firestore.runTransaction { tx ->
                val account = tx.get(accountRef)
                val reward = tx.get(accountRef.collection("rewards").document(rewardId))
                val program = tx.get(programRef)
                val staffProfile = tx.get(firestore.collection("users").document(staff.uid))
                val role = staffProfile.getString("role")?.trim()?.uppercase()
                val active = staffProfile.getString("status")?.equals("ACTIVE", ignoreCase = true) != false
                check(auth.currentUser?.uid == staff.uid && active && role in listOf("BARBER", "ADMIN")) {
                    "Se necesita una cuenta activa de barbero o administrador."
                }
                check(account.getString("qrToken") == normalizeToken(token)) { "El QR del cliente cambió. Vuelve a escanearlo." }
                if (!account.exists() || !reward.exists() || reward.getString("status") != "AVAILABLE" || account.getString("availableRewardId") != rewardId) {
                    throw IllegalStateException("La recompensa no está disponible.")
                }
                val required = (program.getLong("requiredVisits") ?: account.getLong("requiredVisits") ?: DEFAULT_REQUIRED_VISITS).toInt()
                val discount = (program.getLong("rewardPercent") ?: account.getLong("rewardPercent") ?: DEFAULT_REWARD_PERCENT).toInt()

                tx.update(
                    reward.reference,
                    mapOf(
                        "status" to "REDEEMED",
                        "redeemedBy" to staff.uid,
                        "redeemedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    accountRef.collection("transactions").document(transactionId),
                    mapOf(
                        "transactionId" to transactionId,
                        "clientId" to clientId,
                        "clientName" to (account.getString("clientName") ?: "Cliente"),
                        "barberId" to staff.uid,
                        "barberName" to (staff.displayName ?: "Personal"),
                        "barberRole" to role,
                        "type" to "REWARD_REDEEMED",
                        "visits" to 0,
                        "serviceName" to (reward.getString("title") ?: "Recompensa de Lealtad"),
                        "loyaltyCycleId" to reward.getString("loyaltyCycleId"),
                        "rewardId" to rewardId,
                        "source" to "QR_SCAN",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    accountRef.collection("cycles").document(cycleId),
                    mapOf(
                        "cycleId" to cycleId,
                        "clientId" to clientId,
                        "status" to "ACTIVE",
                        "completedVisits" to 0,
                        "requiredVisits" to required,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    accountRef,
                    mapOf(
                        "completedVisits" to 0,
                        "requiredVisits" to required,
                        "rewardPercent" to discount,
                        "activeCycleId" to cycleId,
                        "availableRewardId" to null,
                        "lastRedemptionId" to transactionId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                required
            }.await()
            Result.success(requiredVisits)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "No se pudo canjear la recompensa."))
        }
    }

    private fun secureToken(): String = ByteArray(32).also(SecureRandom()::nextBytes)
        .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    private fun normalizeToken(value: String): String = value.removePrefix("GBL1:").trim()

    private fun defaultProgram() = mapOf(
        "id" to "default",
        "active" to true,
        "requiredVisits" to DEFAULT_REQUIRED_VISITS,
        "rewardType" to "PERCENT_DISCOUNT",
        "rewardPercent" to DEFAULT_REWARD_PERCENT,
        "maxEarnsPerDay" to 1,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun observe(uid: String?) {
        if (uid == activeUid && accountListener != null) return
        accountListener?.remove()
        transactionListener?.remove()
        rewardListener?.remove()
        activeUid = uid
        if (uid == null) {
            _state.value = LoyaltyState(loading = false)
            return
        }
        _state.value = LoyaltyState(loading = true)
        val account = firestore.collection("loyaltyAccounts").document(uid)
        accountListener = account.addSnapshotListener { snapshot, error ->
            if (uid != activeUid) return@addSnapshotListener
            val current = _state.value
            _state.value = current.copy(
                loading = false,
                account = snapshot?.takeIf { it.exists() }?.let {
                    LoyaltyAccount(
                        clientId = uid,
                        qrToken = it.getString("qrToken").orEmpty(),
                        completedVisits = (it.getLong("completedVisits") ?: 0).toInt(),
                        requiredVisits = (it.getLong("requiredVisits") ?: DEFAULT_REQUIRED_VISITS).toInt(),
                        activeCycleId = it.getString("activeCycleId"),
                        rewardPercent = it.getLong("rewardPercent")?.toInt(),
                        availableRewardId = it.getString("availableRewardId"),
                        lastVisitAtMillis = it.getTimestamp("lastVisitAt")?.toDate()?.time
                    )
                },
                error = loyaltyReadError(error)
            )
        }
        transactionListener = account.collection("transactions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshots, error ->
                if (uid != activeUid) return@addSnapshotListener
                if (error != null) _state.value = _state.value.copy(error = loyaltyReadError(error))
                else updateTransactions(snapshots?.documents.orEmpty())
            }
        rewardListener = account.collection("rewards")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10)
            .addSnapshotListener { snapshots, error ->
                if (uid != activeUid) return@addSnapshotListener
                if (error != null) {
                    _state.value = _state.value.copy(error = loyaltyReadError(error))
                    return@addSnapshotListener
                }
                _state.value = _state.value.copy(
                    rewards = snapshots?.documents.orEmpty().map {
                        LoyaltyReward(
                            id = it.id,
                            status = it.getString("status").orEmpty(),
                            discountPercent = (it.getLong("discountPercent") ?: DEFAULT_REWARD_PERCENT).toInt(),
                            createdAtMillis = it.getTimestamp("createdAt")?.toDate()?.time,
                            title = "Corte Gratis"
                        )
                    }
                )
            }
    }

    private fun updateTransactions(documents: List<com.google.firebase.firestore.DocumentSnapshot>) {
        _state.value = _state.value.copy(
            transactions = documents.map {
                LoyaltyTransaction(
                    id = it.id,
                    type = it.getString("type").orEmpty(),
                    visits = (it.getLong("visits") ?: 0).toInt(),
                    serviceName = it.getString("serviceName"),
                    barberName = it.getString("barberName"),
                    createdAtMillis = it.getTimestamp("createdAt")?.toDate()?.time,
                    rewardId = it.getString("rewardId")
                )
            }
        )
    }

    private fun loyaltyReadError(error: FirebaseFirestoreException?): String? = when (error?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "No se pudo cargar Lealtad. Verifica tus permisos e inténtalo nuevamente."
        else -> error?.message
    }

    companion object {
        const val DEFAULT_REQUIRED_VISITS = 7
        const val DEFAULT_REWARD_PERCENT = 100
        const val TIME_ZONE = "America/El_Salvador"
        private val loyaltyZone = ZoneId.of(TIME_ZONE)

        fun isRegisteredToday(lastVisitMillis: Long?, now: Long = System.currentTimeMillis()): Boolean {
            if (lastVisitMillis == null) return false
            val day = Instant.ofEpochMilli(now).atZone(loyaltyZone).toLocalDate()
            val visit = Instant.ofEpochMilli(lastVisitMillis).atZone(loyaltyZone).toLocalDate()
            return visit >= day
        }
    }
}
