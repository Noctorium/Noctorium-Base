package app.noctorium.account

import app.noctorium.language.t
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
    /** In the Friends row alone: the code of the room they are listening together in, to join them there. */
    val room: String? = null,
) {
    /** Under their name, in every player's words. */
    val line: String get() = "@$username" + when {
        friends -> t(" · Friends")
        followsYou -> t(" · Follows you")
        private -> t(" · Private")
        else -> ""
    }

    /** What the button by them says. */
    val followLabel: String get() = when {
        following -> t("Following")
        followsYou -> t("Follow back")
        else -> t("Follow")
    }

    /** What an opened profile says under the name. */
    val about: String get() = when {
        !visible -> t("This account is private. Follow each other to be friends and see the rest.")
        followers == null -> ""
        else -> t("{0} · follows {1}", if (followers == 1) t("1 follower") else t("{0} followers", followers), followed ?: 0)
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

/** Under the switch of [NoctoriumUser.findable], in every player. */
val FINDABLE_ABOUT: String get() = t("Soon other people can run Noctorium servers of their own. People there will be able to find your name, username and picture.")

/** Under the switch of [NoctoriumUser.friendsActivity], in every player. */
val FRIENDS_ACTIVITY_ABOUT: String get() = t("On their Home, while it plays. If you are listening together, they can join your room from there. Friends are people who follow each other.")

/** A song somebody played, and when (ISO 8601). */
@Serializable
data class PersonPlay(val title: String, val artist: String = "", val provider: String = "", val playedAt: String = "")

enum class PeopleList(label: String) {
    FRIENDS("Friends"),
    FOLLOWERS("Followers"),
    FOLLOWING("Following"),
    ;

    private val labelInEnglish = label
    val label: String get() = t(labelInEnglish)

    val code: String get() = name.lowercase()

    /** What an empty one says. */
    val empty: String get() = if (this == FRIENDS) t("No friends yet. Follow somebody; when they follow you back, they are here.") else t("Nobody yet.")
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

    val nobody: String get() = if (searching) t("Nobody by that name.") else list.empty
}

/** What came of asking about people: who, or the service's words for why not. */
data class PeopleReply(val people: List<Person> = emptyList(), val error: String? = null)
