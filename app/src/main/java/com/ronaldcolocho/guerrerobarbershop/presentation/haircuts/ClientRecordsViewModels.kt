package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.DocumentSnapshot
import com.ronaldcolocho.guerrerobarbershop.data.repository.ClientDirectory
import com.ronaldcolocho.guerrerobarbershop.data.repository.ClientRecordsRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class ClientDirectoryState(
    val directory: ClientDirectory? = null,
    val error: String? = null
)

@HiltViewModel
internal class ClientDirectoryViewModel @Inject constructor(
    private val repository: ClientRecordsRepository
) : ViewModel() {
    private val state = MutableStateFlow(ClientDirectoryState())
    val uiState = state.asStateFlow()

    init { refresh() }

    fun refresh() {
        state.value = ClientDirectoryState()
        viewModelScope.launch {
            try {
                state.value = ClientDirectoryState(directory = repository.directory())
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                state.value = ClientDirectoryState(error = "No se pudo cargar la lista de clientes.")
            }
        }
    }
}

internal data class ClientHistoryState(
    val haircuts: List<Haircut> = emptyList(),
    val loading: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val deleting: Boolean = false,
    val deleteMessage: String? = null
)

@HiltViewModel
internal class ClientHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ClientRecordsRepository
) : ViewModel() {
    private val clientId = checkNotNull(savedStateHandle.get<String>("clientId"))
    private val state = MutableStateFlow(ClientHistoryState())
    private var next: DocumentSnapshot? = null
    val uiState = state.asStateFlow()

    init { loadPage() }

    fun loadPage() {
        if (state.value.loading || state.value.deleting) return
        state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val page = repository.history(clientId, next)
                next = page.next
                state.update {
                    it.copy(haircuts = it.haircuts + page.haircuts, hasMore = next != null)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                state.update { it.copy(error = "No se pudo cargar el historial de cortes.") }
            } finally {
                state.update { it.copy(loading = false) }
            }
        }
    }

    fun delete(haircut: Haircut) {
        val current = state.value
        if (current.loading || current.deleting || current.haircuts.none { it.id == haircut.id }) return
        state.update { it.copy(deleting = true, deleteMessage = null) }
        viewModelScope.launch {
            try {
                repository.delete(clientId, haircut.id)
                state.update {
                    it.copy(haircuts = it.haircuts.filterNot { photo -> photo.id == haircut.id }, deleteMessage = "Foto eliminada.")
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                state.update { it.copy(deleteMessage = "No se pudo eliminar la foto. Intenta nuevamente.") }
            } finally {
                state.update { it.copy(deleting = false) }
            }
        }
    }

    fun dismissDeleteMessage() {
        state.update { it.copy(deleteMessage = null) }
    }
}
