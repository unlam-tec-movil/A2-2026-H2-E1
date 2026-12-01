package ar.edu.unlam.mobile.movil22026h2.data.repositories

import ar.edu.unlam.mobile.movil22026h2.data.datasources.model.Post
import ar.edu.unlam.mobile.movil22026h2.data.datasources.network.TuiterApi
import ar.edu.unlam.mobile.movil22026h2.data.datasources.network.dto.CreatePostRequest
import ar.edu.unlam.mobile.movil22026h2.data.datasources.network.interfaces.PostApi
import ar.edu.unlam.mobile.movil22026h2.data.mappers.toDomain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import retrofit2.HttpException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Fuente de verdad del feed: la API. Si no hay conexión se mantienen los
 * posts de ejemplo (HU-07) para que la pantalla no quede vacía.
 * Implementa el contrato de PostRepository.
 */
class ApiPostRepository
    @Inject
    constructor(
        private val api: TuiterApi,
        private val postApi: PostApi,
        private val fallback: FakePostRepositoryImpl,
    ) : PostRepository {
        // Cada post creado incrementa este contador y provoca un nuevo fetch.
        private val refresh = MutableStateFlow(0)

        private fun fetch(page: Int): Flow<List<Post>> =
            flow {
                emit(
                    api
                        .getFeed(page = page, onlyParents = true)
                        .map { it.toDomain() },
                )
            }.catch { error ->
                if (error is CancellationException) throw error
                emitAll(fallback.observePosts(page))
            }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observePosts(page: Int): Flow<List<Post>> = refresh.flatMapLatest { fetch(page) }

        override suspend fun createPost(content: String) {
            val trimmedContent = content.trim()
            require(trimmedContent.isNotEmpty()) { "El contenido del post no puede estar vacío" }
            api.createPost(CreatePostRequest(message = trimmedContent))
            refresh.update { it + 1 }
        }

        override suspend fun getPost(id: Int): Post {
            val response = postApi.getPost(id)
            if (!response.isSuccessful) throw HttpException(response)
            return response.body()?.toDomain()
                ?: throw IllegalStateException("La API no devolvió el post $id")
        }

        override suspend fun getReplies(id: Int): List<Post> {
            val response = postApi.getReplies(id)
            if (!response.isSuccessful) throw HttpException(response)
            return response.body().orEmpty().map { it.toDomain() }
        }

        // HU-10: publicar una respuesta a un post.
        override suspend fun createReply(
            id: Int,
            content: String,
        ) {
            val trimmedContent = content.trim()

            require(trimmedContent.isNotEmpty()) {
                "La respuesta no puede estar vacía"
            }

            val response =
                postApi.createReply(
                    id = id,
                    request = CreatePostRequest(message = trimmedContent),
                )

            if (!response.isSuccessful) {
                throw HttpException(response)
            }
        }
    }
