package com.ronaldcolocho.guerrerobarbershop.presentation.loyalty

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.ronaldcolocho.guerrerobarbershop.data.repository.LoyaltyRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.LoyaltyState
import com.ronaldcolocho.guerrerobarbershop.data.repository.VerifiedScan
import com.ronaldcolocho.guerrerobarbershop.data.repository.VisitAlreadyRegistered
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyClientPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class LoyaltyStaffState(
    val role: String? = null, val verifyingRole: Boolean = true, val roleError: String? = null,
    val loadingClient: Boolean = false,
    val client: LoyaltyClientPreview? = null, val scannedToken: String? = null,
    val completed: LoyaltyClientPreview? = null, val rewardRedeemed: Boolean = false, val error: String? = null
) {
    val canRegister get() = role == "admin" || role == "barber"
    val canShowQr get() = role == "client"
}

data class VerifiedScanState(
    val entries: List<VerifiedScan> = emptyList(),
    val loading: Boolean = true,
    val hasMore: Boolean = false,
    val error: Boolean = false
)

@HiltViewModel
class LoyaltyViewModel @Inject constructor(
    private val repository: LoyaltyRepository,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : ViewModel() {
    val loyalty: StateFlow<LoyaltyState> = repository.state
    private val _staff = MutableStateFlow(LoyaltyStaffState())
    val staff: StateFlow<LoyaltyStaffState> = _staff.asStateFlow()
    private val _verifiedScans = MutableStateFlow(VerifiedScanState())
    val verifiedScans: StateFlow<VerifiedScanState> = _verifiedScans.asStateFlow()
    private var roleListener: ListenerRegistration? = null
    private var roleUid: String? = null
    private var staffJob: Job? = null
    private var qrJob: Job? = null
    private var scanHistoryJob: Job? = null
    private var scanHistoryCursor: DocumentSnapshot? = null
    private var scanHistoryRetryReset = true
    private val authListener = FirebaseAuth.AuthStateListener { observeRole(it.currentUser?.uid) }
    init {
        auth.addAuthStateListener(authListener)
    }
    private fun observeRole(uid: String?) {
        staffJob?.cancel()
        qrJob?.cancel()
        resetScanHistory()
        roleListener?.remove()
        roleListener = null
        roleUid = uid
        _staff.value = LoyaltyStaffState(verifyingRole = uid != null)
        if (uid == null) return
        roleListener = firestore.collection("users").document(uid).addSnapshotListener { doc, error ->
            if (roleUid != uid) return@addSnapshotListener
            val active = doc?.getString("status")?.equals("ACTIVE", true) != false
            val normalizedRole = if (error == null && active) doc?.getString("role")?.trim()?.lowercase() else null
            if (_staff.value.canShowQr && normalizedRole != "client") qrJob?.cancel()
            if (_staff.value.role != normalizedRole) {
                staffJob?.cancel()
                resetScanHistory()
                _staff.value = _staff.value.copy(client = null, completed = null, rewardRedeemed = false, scannedToken = null, loadingClient = false)
            }
            _staff.value = _staff.value.copy(
                role = normalizedRole,
                verifyingRole = false,
                roleError = error?.message ?: if (normalizedRole == null) "No se pudo verificar el rol de esta cuenta." else null
            )
        }
    }
    override fun onCleared() {
        roleListener?.remove()
        auth.removeAuthStateListener(authListener)
        super.onCleared()
    }

    private fun resetScanHistory() {
        scanHistoryJob?.cancel()
        scanHistoryCursor = null
        scanHistoryRetryReset = true
        _verifiedScans.value = VerifiedScanState()
    }

    fun loadVerifiedScans(reset: Boolean = true) {
        val uid = roleUid ?: return
        if (!_staff.value.canRegister || scanHistoryJob?.isActive == true) return
        val after = if (reset) null else scanHistoryCursor ?: return
        scanHistoryRetryReset = reset
        _verifiedScans.value = _verifiedScans.value.copy(loading = true, error = false)
        scanHistoryJob = viewModelScope.launch {
            try {
                val page = repository.verifiedScans(uid, after)
                if (roleUid != uid || !_staff.value.canRegister) return@launch
                scanHistoryCursor = page.next
                val entries = if (reset) page.scans else (_verifiedScans.value.entries + page.scans).distinctBy { it.id }
                _verifiedScans.value = VerifiedScanState(entries, loading = false, hasMore = page.next != null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _verifiedScans.value = _verifiedScans.value.copy(loading = false, error = true)
            }
        }
    }

    fun retryVerifiedScans() = loadVerifiedScans(scanHistoryRetryReset)
    fun ensureQr() {
        if (!_staff.value.canShowQr || qrJob?.isActive == true || loyalty.value.qrToken != null) return
        qrJob = viewModelScope.launch {
            _staff.value = _staff.value.copy(error = null)
            repository.ensureAccount().onFailure { _staff.value = _staff.value.copy(error = it.message) }
        }
    }
    fun lookup(token: String) { if (_staff.value.loadingClient) return
        staffJob = viewModelScope.launch {
        if (_staff.value.loadingClient) return@launch
        if (!_staff.value.canRegister) { _staff.value = _staff.value.copy(error = "Solo las cuentas BARBER o ADMIN pueden registrar visitas."); return@launch }
        _staff.value = _staff.value.copy(loadingClient = true, client = null, completed = null, rewardRedeemed = false, error = null, scannedToken = token)
        repository.lookup(token).fold({ _staff.value = _staff.value.copy(loadingClient = false, client = it) }, { _staff.value = _staff.value.copy(loadingClient = false, error = it.message) })
    } }
    fun confirm(serviceId: String) {
        if (_staff.value.loadingClient) return
        staffJob = viewModelScope.launch {
            if (_staff.value.loadingClient || !_staff.value.canRegister) return@launch
            val client = _staff.value.client ?: return@launch
            if (client.availableRewards.isNotEmpty() || client.alreadyRegisteredToday) return@launch
            val token = _staff.value.scannedToken ?: return@launch
            _staff.value = _staff.value.copy(loadingClient = true, error = null)
            repository.registerVisit(token, serviceId).onSuccess {
                _staff.value = _staff.value.copy(loadingClient = false, completed = it, client = null)
            }.onFailure { error ->
                if (error is VisitAlreadyRegistered) {
                    _staff.value = _staff.value.copy(
                        loadingClient = false,
                        client = client.copy(alreadyRegisteredToday = true, lastVisitMillis = error.lastVisitMillis)
                    )
                } else {
                    _staff.value = _staff.value.copy(loadingClient = false, error = error.message)
                }
            }
        }
    }
    fun redeem(rewardId: String) { if (_staff.value.loadingClient) return
        staffJob = viewModelScope.launch {
            if (_staff.value.loadingClient || !_staff.value.canRegister) return@launch
            val client = _staff.value.client ?: return@launch
            val token = _staff.value.scannedToken ?: return@launch
            if (client.availableRewards.none { it.id == rewardId }) return@launch
            _staff.value = _staff.value.copy(loadingClient = true, error = null)
            repository.redeem(client.clientId, rewardId, token).onSuccess { required ->
                _staff.value = _staff.value.copy(
                    loadingClient = false,
                    completed = client.copy(progress = 0, requiredVisits = required, availableRewards = emptyList()),
                    rewardRedeemed = true,
                    client = null
                )
            }.onFailure { _staff.value = _staff.value.copy(loadingClient = false, error = it.message) }
    } }
    fun scanAnother() {
        staffJob?.cancel()
        _staff.value = _staff.value.copy(
            loadingClient = false, client = null, scannedToken = null,
            completed = null, rewardRedeemed = false, error = null
        )
    }
    fun clearError() { _staff.value = _staff.value.copy(error = null) }
}
