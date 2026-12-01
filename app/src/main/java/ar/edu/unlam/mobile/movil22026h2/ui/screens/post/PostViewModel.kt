package ar.edu.unlam.mobile.movil22026h2.ui.screens.post

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ar.edu.unlam.mobile.movil22026h2.data.datasources.model.Post
import ar.edu.unlam.mobile.movil22026h2.data.repositories.PostRepository
import ar.edu.unlam.mobile.movil22026h2.di.NetworkPosts
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PostDetailUiState(
    val isLoading: Boolean = false,
    val post: Post? = null,
    val replies: List<Post> = emptyList(),
    val error: String? = null,
    // HU-10
    val replyText: String = "",
    val isSending: Boolean = false,
    val replyError: String? = null,
    val needsRefresh: Boolean = false,
) {
    val canSendReply: Boolean
        get() =
            post != null &&
                replyText.isNotBlank() &&
                !isLoading &&
                !isSending &&
                !needsRefresh
}

@HiltViewModel
class PostViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        @NetworkPosts private val repository: PostRepository,
    ) : ViewModel() {
        private val postId =
            checkNotNull(savedStateHandle.get<Int>("postId"))

        private val _uiState =
            MutableStateFlow(PostDetailUiState())

        val uiState: StateFlow<PostDetailUiState> =
            _uiState.asStateFlow()

        init {
            load()
        }

        // HU-09: cargar el post y sus respuestas.
        private fun load() {
            viewModelScope.launch {
                _uiState.value =
                    PostDetailUiState(isLoading = true)

                try {
                    val post = repository.getPost(postId)
                    val replies = repository.getReplies(postId)

                    _uiState.value =
                        PostDetailUiState(
                            post = post,
                            replies = replies,
                        )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.value =
                        PostDetailUiState(
                            error =
                                e.message
                                    ?: "No se pudo cargar el post",
                        )
                }
            }
        }

        fun retry() {
            load()
        }

        // HU-10: actualizar el texto de la respuesta.
        fun onReplyTextChange(text: String) {
            if (_uiState.value.isSending) return

            _uiState.update { state ->
                state.copy(
                    replyText = text,
                    replyError =
                        if (state.needsRefresh) {
                            state.replyError
                        } else {
                            null
                        },
                )
            }
        }

        // HU-10: enviar la respuesta.
        fun sendReply() {
            val currentState = _uiState.value

            if (!currentState.canSendReply) return

            val message = currentState.replyText.trim()

            _uiState.update {
                it.copy(
                    isSending = true,
                    replyError = null,
                )
            }

            viewModelScope.launch {
                try {
                    try {
                        repository.createReply(
                            id = postId,
                            content = message,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                replyError =
                                    "No se pudo enviar la respuesta. Reintentá.",
                            )
                        }

                        return@launch
                    }

                    // Solo borramos el texto si la API
                    // confirmó que se publicó correctamente.
                    _uiState.update {
                        it.copy(
                            replyText = "",
                            needsRefresh = true,
                        )
                    }

                    // Actualizamos las respuestas desde la API.
                    refreshReplies()
                } finally {
                    _uiState.update {
                        it.copy(isSending = false)
                    }
                }
            }
        }

        private suspend fun refreshReplies() {
            try {
                val updatedReplies =
                    repository.getReplies(postId)

                _uiState.update {
                    it.copy(
                        replies = updatedReplies,
                        needsRefresh = false,
                        replyError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        needsRefresh = true,
                        replyError =
                            "La respuesta se publicó, pero no se pudo actualizar la lista.",
                    )
                }
            }
        }

        fun retryReplies() {
            val state = _uiState.value

            if (state.isSending || !state.needsRefresh) return

            _uiState.update {
                it.copy(
                    isSending = true,
                    replyError = null,
                )
            }

            viewModelScope.launch {
                try {
                    refreshReplies()
                } finally {
                    _uiState.update {
                        it.copy(isSending = false)
                    }
                }
            }
        }
    }
