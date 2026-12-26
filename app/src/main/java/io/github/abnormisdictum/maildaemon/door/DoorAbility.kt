package io.github.abnormisdictum.maildaemon.door

/** What the launcher may do with the mail. Each is a switch of its own in Settings, off until the user turns it on. */
enum class DoorAbility(val key: String, val title: String, val help: String) {
    Read("read", "Search and read mail", "What it reads goes to the AI you chose in the launcher."),
    Send("send", "Send mail", "From any of your accounts. The launcher asks you before each one."),
    Move("move", "Move mail to other folders", "The launcher asks you before each one."),
    Delete("delete", "Delete mail", "In MailDaemon, or on the mail server too. The launcher asks you before each one."),
    ;

    companion object {
        fun fromKeys(keys: Set<String>): Set<DoorAbility> = entries.filter { it.key in keys }.toSet()
    }
}
