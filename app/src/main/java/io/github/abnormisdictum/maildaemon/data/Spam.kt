package io.github.abnormisdictum.maildaemon.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The spam filter: the user's own settings, spam rules, and why a message counts as spam.

@Serializable
data class SpamLearned(val spam: Int = 0, val good: Int = 0)

@Serializable
data class SpamFilter(
    val enabled: Boolean = true,
    val threshold: Int = 90,
    val action: String = "junk",
    @SerialName("mark_read") val markRead: Boolean = false,
    @SerialName("trust_known") val trustKnown: Boolean = true,
    @SerialName("learn_folders") val learnFolders: Boolean = true,
    @SerialName("use_ai") val useAi: Boolean = false,
    @SerialName("ai_available") val aiAvailable: Boolean = false,
    val learned: SpamLearned = SpamLearned(),
)

suspend fun Api.spam(): SpamFilter = get("/mail/spam")

/** Changes one setting; the others stay as they are. */
suspend fun Api.saveSpam(field: String, value: Any): SpamFilter = send("PUT", "/mail/spam", jsonOf(field to value))
suspend fun Api.forgetSpam() = call("DELETE", "/mail/spam/learned")

/** Marks one message as spam; it then goes where the user's settings say. */
suspend fun Api.markSpam(id: String) {
    val r = bulk(Target.Ids(listOf(id)), MailAction("spam"))
    r.failed.firstOrNull()?.let { throw ApiException(Problem(detail = it.reason)) }
}

fun strictness(threshold: Int): String = when {
    threshold >= 95 -> "Careful"
    threshold >= 85 -> "Normal"
    threshold >= 70 -> "Strict"
    else -> "Very strict"
}

/** A spam rule says whether mail is spam, and nothing else. */
val Rule.isSpamRule: Boolean get() = actions.any { it.type == "spam" || it.type == "not_spam" }

/** A rule that mail from one address is always spam, or never. */
fun senderSpamRule(address: String, spam: Boolean) = Rule(
    name = ((if (spam) "Always spam: " else "Never spam: ") + address).take(100),
    conditions = listOf(Condition("from", "contains", "<$address>")),
    actions = listOf(MailAction(if (spam) "spam" else "not_spam")),
)

/** Why a message is marked as spam, in a sentence. */
val MessageDetail.spamReason: String
    get() = when {
        spamBy == "user" -> "You marked it as spam."
        spamReasons.isNullOrEmpty() -> "A spam rule matched it."
        else -> "Because ${spamReasons.joinToString("; ")}." + if (spamBy == "filter") " Spam score: $spamScore of 100." else ""
    }
