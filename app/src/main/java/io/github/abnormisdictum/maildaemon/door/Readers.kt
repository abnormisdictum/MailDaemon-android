package io.github.abnormisdictum.maildaemon.door

/** Remembers which chats may read the mail, until the app stops. */
class Readers {
    private val allowed = LinkedHashSet<String>()

    @Synchronized
    fun may(chat: String): Boolean = chat in allowed

    @Synchronized
    fun allow(chat: String) {
        allowed += chat
        if (allowed.size > MOST) allowed.remove(allowed.first())
    }

    /** Another user or server: every chat is asked about anew. */
    @Synchronized
    fun forget() = allowed.clear()

    private companion object {
        const val MOST = 200
    }
}
