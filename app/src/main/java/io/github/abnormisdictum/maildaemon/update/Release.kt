package io.github.abnormisdictum.maildaemon.update

/** A newer version of this app: where its APK is, how big it is, and the SHA-256 fingerprint it must have. */
data class Release(val version: String, val link: String, val bytes: Long, val print: String)

/** The question whether to take [release]. [percent] says how much of it is here, once the user wants it; [problem] what went wrong. */
data class Offer(val release: Release, val percent: Int? = null, val problem: String = "")

/** Something that kept an update from working, in a sentence for the user. */
class UpdateProblem(override val message: String, cause: Throwable? = null) : Exception(message, cause)
