package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Keeps login codes from the assistant, by the same rule as Alfodr Launcher. */
object HideCodes {
    private val codeWords =
        Regex("""(?i)\b(code|código|codice|kod|passwort|kennwort|contraseña|mot de passe|passcode|otp|pin|one[- ]time|verif\w*|2fa|log[- ]?in|sign[- ]?in|authenti\w*|password|token|security)\b""")
    private val code = Regex("""(?<![\w£$€])(?:[A-Z]-)?(?:\d{3,4}[ -]\d{3,4}|(?=[A-Z0-9]*\d[A-Z0-9]*\d)[A-Z0-9]{4,10})(?!\w)""")

    /** The values of a mail that hold its words. */
    private val words = listOf("subject", "text", "start")

    fun areIn(text: String): Boolean = codeWords.containsMatchIn(text) && code.containsMatchIn(text)

    /** [mail] with its codes hidden. The word that gives a code away may be in the subject, and the code in the text. */
    fun inMail(mail: JsonObject): JsonObject =
        if (areIn(words.joinToString("\n") { mail.str(it) })) JsonObject(mail + words.filter { it in mail }.associateWith { JsonPrimitive(mail.str(it).replace(code, "[code hidden]")) }) else mail
}
