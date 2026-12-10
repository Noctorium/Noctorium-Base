package app.noctorium.account

import kotlinx.serialization.Serializable

/**
 * Somebody on Noctorium, as the account server says them to the listener: never an email address, and what they are to
 * the listener and the listener to them. Two people who follow each other are friends.
 */
@Serializable
data class Person(
    val username: String,
    val name: String,
    val avatarUrl: String? = null,
    val private: Boolean = false,
    val following: Boolean = false,
    val followsYou: Boolean = false,
    val friends: Boolean = false,
    /** From a profile that was opened: whether the rest of it may be seen, and the rest of it. */
    val you: Boolean = false,
    val visible: Boolean = true,
    val followers: Int? = null,
    val followed: Int? = null,
    /** What they play now; null when nothing, or where it may not be seen. */
    val nowPlaying: PersonTrack? = null,
    /** Their last plays, newest first; null where they may not be seen or are not shared. */
    val recentPlays: List<PersonPlay>? = null,
) {
    /** Under their name, in every player's words. */
    val line: String get() = "@$username" + when {
        friends -> " · Friends"
        followsYou -> " · Follows you"
        private -> " · Private"
        else -> ""
    }

    /** What the button by them says. */
    val followLabel: String get() = when {
        following -> "Following"
        followsYou -> "Follow back"
        else -> "Follow"
    }

    /** What an opened profile says under the name. */
    val about: String get() = when {
        !visible -> "This account is private. Follow each other to be friends and see the rest."
        followers == null -> ""
        else -> "${if (followers == 1) "1 follower" else "$followers followers"} · follows ${followed ?: 0}"
    }
}

/** A song somebody is playing, as their player said it. */
@Serializable
data class PersonTrack(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val artworkUrl: String? = null,
    val url: String? = null,
    val provider: String? = null,
)

/** A song somebody played, and when (ISO 8601). */
@Serializable
data class PersonPlay(val title: String, val artist: String = "", val provider: String = "", val playedAt: String = "")

enum class PeopleList(val label: String) {
    FRIENDS("Friends"),
    FOLLOWERS("Followers"),
    FOLLOWING("Following"),
    ;

    val code: String get() = name.lowercase()

    /** What an empty one says. */
    val empty: String get() = if (this == FRIENDS) "No friends yet. Follow somebody; when they follow you back, they are here." else "Nobody yet."
}

/** The People part of an account screen: what is searched for or which list is shown, and who was found. */
data class PeopleState(
    val query: String = "",
    val list: PeopleList = PeopleList.FRIENDS,
    val found: List<Person> = emptyList(),
    val opened: Person? = null,
    val loading: Boolean = false,
    val error: String? = null,
) {
    /** A letter is not a search. */
    val searching: Boolean get() = query.trim().removePrefix("@").length >= 2

    val nobody: String get() = if (searching) "Nobody by that name." else list.empty
}

/** What came of asking about people: who, or the service's words for why not. */
data class PeopleReply(val people: List<Person> = emptyList(), val error: String? = null)
