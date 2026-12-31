package io.github.abnormisdictum.maildaemon.door

/** When the user is asked before the assistant reads. Before a change they always are. */
enum class AskToRead(val key: String, val title: String) {
    EachTime("each_time", "Every time"),
    OncePerChat("once_per_chat", "Once per chat"),
    Never("never", "Never"),
    ;

    companion object {
        fun fromKey(key: String): AskToRead = entries.firstOrNull { it.key == key } ?: OncePerChat
    }
}
