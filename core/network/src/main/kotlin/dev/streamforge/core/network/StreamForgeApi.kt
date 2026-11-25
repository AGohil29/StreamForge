package dev.streamforge.core.network

import dev.streamforge.core.network.dto.AnalyticsBatchDto
import dev.streamforge.core.network.dto.CreateProfileDto
import dev.streamforge.core.network.dto.DownloadAuthorizationDto
import dev.streamforge.core.network.dto.GenreDto
import dev.streamforge.core.network.dto.HomeDto
import dev.streamforge.core.network.dto.LoginRequestDto
import dev.streamforge.core.network.dto.LogoutRequestDto
import dev.streamforge.core.network.dto.PageDto
import dev.streamforge.core.network.dto.PlaybackDto
import dev.streamforge.core.network.dto.ProfileDto
import dev.streamforge.core.network.dto.ProgressDto
import dev.streamforge.core.network.dto.RefreshRequestDto
import dev.streamforge.core.network.dto.TitleDetailsDto
import dev.streamforge.core.network.dto.TitleSummaryDto
import dev.streamforge.core.network.dto.TokenResponseDto
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** API contract (docs/MOCK_BACKEND.md). Identical for the mock and remote flavours. */
interface StreamForgeApi {
    @POST("v1/auth/login")
    suspend fun login(@Body body: LoginRequestDto): TokenResponseDto

    @POST("v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequestDto)

    @GET("v1/profiles")
    suspend fun profiles(): List<ProfileDto>

    @POST("v1/profiles")
    suspend fun createProfile(@Body body: CreateProfileDto): ProfileDto

    @PATCH("v1/profiles/{id}")
    suspend fun updateProfile(@Path("id") id: String, @Body body: ProfileDto): ProfileDto

    @DELETE("v1/profiles/{id}")
    suspend fun deleteProfile(@Path("id") id: String)

    @GET("v1/home")
    suspend fun home(@Query("profile_id") profileId: String, @Query("max_rank") maxRank: Int): HomeDto

    @GET("v1/titles/{id}")
    suspend fun title(@Path("id") id: String, @Query("max_rank") maxRank: Int): TitleDetailsDto

    @GET("v1/titles/{id}/related")
    suspend fun related(@Path("id") id: String, @Query("max_rank") maxRank: Int): List<TitleSummaryDto>

    @GET("v1/genres")
    suspend fun genres(): List<GenreDto>

    @GET("v1/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("type") type: String?,
        @Query("genre") genre: String?,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int,
        @Query("max_rank") maxRank: Int,
    ): PageDto<TitleSummaryDto>

    @GET("v1/playback/{contentId}")
    suspend fun playback(@Path("contentId") contentId: String, @Query("profile_id") profileId: String): PlaybackDto

    @POST("v1/downloads/{contentId}/authorize")
    suspend fun authorizeDownload(@Path("contentId") contentId: String, @Query("profile_id") profileId: String): DownloadAuthorizationDto

    @PUT("v1/progress/{profileId}/{contentId}")
    suspend fun putProgress(@Path("profileId") profileId: String, @Path("contentId") contentId: String, @Body body: ProgressDto)

    @PUT("v1/watchlist/{profileId}/{titleId}")
    suspend fun addToWatchlist(@Path("profileId") profileId: String, @Path("titleId") titleId: String)

    @DELETE("v1/watchlist/{profileId}/{titleId}")
    suspend fun removeFromWatchlist(@Path("profileId") profileId: String, @Path("titleId") titleId: String)

    @POST("v1/analytics/batch")
    suspend fun uploadAnalytics(@Body body: AnalyticsBatchDto)
}

/** Refresh runs on a client with no Authenticator (prevents refresh recursion). Blocking by design. */
interface AuthApi {
    @POST("v1/auth/refresh")
    fun refresh(@Body body: RefreshRequestDto): Call<TokenResponseDto>
}
