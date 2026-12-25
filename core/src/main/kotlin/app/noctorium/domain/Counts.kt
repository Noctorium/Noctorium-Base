package app.noctorium.domain

import app.noctorium.language.t

/**
 * "1 track", not "1 tracks".
 *
 * Here rather than in either application because both of them count tracks, both of them got it wrong in
 * some places and right in others, and a rule that lives in one screen is a rule that the next screen will
 * be written without.
 */
fun pluralTracks(count: Int): String = if (count == 1) t("1 track") else t("{0} tracks", count)

/** "1 song", "42 songs" in English, and as the language in use counts [one] and [many] anywhere else. */
fun counted(count: Int, one: String, many: String = "${one}s"): String = if (count == 1) t("1 $one") else t("{0} $many", count)
