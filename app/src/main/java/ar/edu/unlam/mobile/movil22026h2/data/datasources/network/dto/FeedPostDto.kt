package ar.edu.unlam.mobile.movil22026h2.data.datasources.network.dto

import com.google.gson.annotations.SerializedName

/**
 * Post tal como lo devuelve GET /api/v1/me/feed.
 * La API usa lowercase/snake_case, por eso cada campo necesita @SerializedName.
 */
data class FeedPostDto(
    @SerializedName("id") val id: Int,
    @SerializedName("message") val message: String,
    @SerializedName("parent_id") val parentId: Int,
    @SerializedName("author") val author: String,
    @SerializedName("avatar_url") val avatarUrl: String,
    @SerializedName("likes") val likes: Int,
    @SerializedName("liked") val liked: Boolean,
    @SerializedName("date") val date: String,
)
