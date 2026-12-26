package io.github.abnormisdictum.maildaemon.door

/**
 * What the launcher may do with the mail. Each is a switch of its own in
 * Settings, off until the user turns it on. One that [needs] another works
 * only with it.
 */
enum class DoorAbility(val key: String, val title: String, val help: String, val needs: DoorAbility? = null) {
    Read("read", "Search and read mail", "What it reads goes to the AI you chose in the launcher."),
    Pictures(
        "pictures", "Send pictures of emails",
        "For mail without plain text: it is drawn on this phone, and the AI sees how it looks. The AI must be able to see pictures.", needs = Read,
    ),
    RemotePictures(
        "remote_pictures", "Include pictures from the internet",
        "They load through your MailDaemon server. Senders can tell that the mail was opened.", needs = Pictures,
    ),
    Send("send", "Send mail", "From any of your accounts. The launcher asks you before each one."),
    Move("move", "Move mail to other folders", "The launcher asks you before each one."),
    Delete("delete", "Delete mail", "In MailDaemon, or on the mail server too. The launcher asks you before each one."),
    ;

    fun possible(on: Set<DoorAbility>): Boolean = needs == null || needs in on

    companion object {
        fun fromKeys(keys: Set<String>): Set<DoorAbility> = entries.filter { it.key in keys }.toSet()

        /** Without those whose needs are not met. In order, as a need comes before what needs it. */
        fun met(wanted: Set<DoorAbility>): Set<DoorAbility> =
            entries.fold(emptySet()) { on, ability -> if (ability in wanted && ability.possible(on)) on + ability else on }
    }
}
