package io.github.abnormisdictum.maildaemon.data

/** What the Delete button of a notification does: ask where to delete, or delete without asking. */
enum class DeleteChoice(val key: String, val title: String) {
    Ask("ask", "Ask me"),
    Here("here", "Only in MailDaemon"),
    Everywhere("everywhere", "Also on the mail server");

    companion object {
        /** The choice saved under [key]; Ask when there is none or it is unknown. */
        fun fromKey(key: String): DeleteChoice = entries.firstOrNull { it.key == key } ?: Ask
    }
}
