package app.noctorium.social

import app.noctorium.domain.ARTIST_NAMED
import app.noctorium.domain.ForgivingListSerializer
import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import app.noctorium.language.t
import kotlinx.serialization.Serializable

/**
 * An artist the listener follows, kept in the settings. Following is Noctorium's own on every service; on SoundCloud and
 * YouTube Music, signed in, it is the account's as well.
 */
@Serializable
data class FollowedArtist(
    val provider: ProviderType,
    val name: String,
    /** The service's own name for them -- SoundCloud's number, YouTube's channel, "artist:123" -- or blank until known. */
    val id: String = "",
    /** Their profile, where that is what names them: SoundCloud. */
    val page: String? = null,
) {
    /** The same artist, by the surest thing both are known by. */
    fun isSameAs(other: FollowedArtist): Boolean = when {
        provider != other.provider -> false
        id.isNotEmpty() && other.id.isNotEmpty() -> id == other.id
        page != null && other.page != null -> page.equals(other.page, ignoreCase = true)
        else -> name.equals(other.name, ignoreCase = true)
    }
}

/** Artists, leaving out one from a service this build does not know. */
object FollowedArtistsSerializer : ForgivingListSerializer<FollowedArtist>(FollowedArtist.serializer())

/** The artist whose page [page] is; null where there is nobody to follow. A YouTube video's artist is YouTube Music's. */
fun followedArtistOf(page: Playlist): FollowedArtist? {
    val provider = when (page.provider) {
        ProviderType.LOCAL, ProviderType.RADIO -> return null
        ProviderType.YOUTUBE_VIDEO -> ProviderType.YOUTUBE_MUSIC
        else -> page.provider
    }
    return FollowedArtist(
        provider = provider,
        name = page.title,
        id = page.id.takeUnless { it.startsWith(ARTIST_NAMED) }.orEmpty(),
        page = page.sourceUrl?.takeIf { provider == ProviderType.SOUNDCLOUD }?.removeSuffix("/tracks")?.trimEnd('/'),
    )
}

/** An artist and what their account on the service says, before the listener's own follows are laid over it. */
data class KnownFollow(
    val artist: FollowedArtist,
    /** Whether following reaches the listener's account on the service: signed in, on one that has follows here. */
    val reachesAccount: Boolean,
    /** Whether the account follows them; null until it has said. */
    val onAccount: Boolean? = null,
    /** What came of the last press, to show beside the button. */
    val note: String? = null,
) {
    fun shown(followed: List<FollowedArtist>) =
        ArtistFollow(artist, onAccount == true || followed.any(artist::isSameAs), reachesAccount, onAccount == true, note)
}

/** What a Follow button shows. */
data class ArtistFollow(
    val artist: FollowedArtist,
    val following: Boolean,
    val reachesAccount: Boolean,
    /** Followed on the account, and not only in Noctorium. */
    val onAccount: Boolean = false,
    val note: String? = null,
) {
    val name: String get() = artist.name

    /** The button on their own page, where whose it is needs no saying: what it does, and where. */
    val label: String
        get() = when {
            following && onAccount -> t("Following on {0}", artist.provider.displayName)
            following -> t("Following in Noctorium")
            reachesAccount -> t("Follow on {0}", artist.provider.displayName)
            else -> t("Follow in Noctorium")
        }

    /** The button by the player, which names them. */
    val labelWithName: String
        get() = when {
            following -> t("Following {0}", name)
            reachesAccount -> t("Follow {0}", name)
            else -> t("Follow {0} in Noctorium", name)
        }
}
