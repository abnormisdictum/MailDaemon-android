package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.ApiException
import kotlinx.coroutines.CoroutineScope

/**
 * Decides whether something is done for Alfodr Launcher. The order of the
 * checks matters: what is switched off is refused before anything else is said
 * about it, and the user is never asked about what can't work.
 */
class DoorDesk(
    scope: CoroutineScope,
    private val commands: DoorCommands,
    private val switches: DoorSwitches,
    private val codes: Codes,
    private val readers: Readers,
    private val notes: DoorNotes,
    private val isLocked: () -> Boolean,
    private val isSignedIn: () -> Boolean,
) {
    private val once = Once<Reply>(scope)

    /** Does what is [asked], or gives the question the user has to answer first. What the launcher asked itself is done once for each yes. */
    suspend fun answer(asked: Asked): Reply {
        val mark = (asked.consent as? Consent.Given)?.once.orEmpty()
        return if (mark.isEmpty()) noted(asked) else once.run(mark) { noted(asked) }
    }

    private suspend fun noted(asked: Asked): Reply {
        var plan: Plan? = null
        val reply = try {
            val agreed = (asked.consent as? Consent.Answered)?.let { agreed(asked, it) }
            checkAllowed(asked.tool)
            asked.tool.check(asked.values)
            plan = commands.plan(asked.tool, DoorRequest(asked.values), switches.on)
            decided(asked, agreed, plan)
        } catch (e: DoorError) {
            e
        } catch (e: ApiException) {
            DoorError.of(e)
        }
        notes.note(asked, plan?.about.orEmpty(), reply)
        return reply
    }

    /** The question the user said yes to. Its code is used up here, whatever they said. */
    private fun agreed(asked: Asked, answered: Consent.Answered): String {
        val question = codes.take(answered.code, asked.tool, asked.values) ?: throw DoorError(DoorError.EXPIRED, "That yes is no longer valid. Nothing was done now. Tell the user.")
        return when (answered.said) {
            Said.Yes -> question
            Said.No -> throw DoorError(DoorError.DECLINED, "The user said no. Nothing was done. Do not ask again unless the user brings it up.")
            Said.Nothing -> throw DoorError(DoorError.NO_ANSWER, "The user did not answer. Nothing was done. Do not try again by yourself.")
        }
    }

    private fun checkAllowed(tool: MailTool) {
        if (!tool.isOn(switches.on)) throw DoorError.denied(tool.title)
        if (isLocked()) throw DoorError(DoorError.LOCKED, "Unlock the phone first.")
        if (!isSignedIn()) throw DoorError(DoorError.SIGNED_OUT, "You are signed out. Open MailDaemon to sign in.")
    }

    private suspend fun decided(asked: Asked, agreed: String?, plan: Plan): Reply {
        val forChat = asked.tool.readOnly && asked.chat.isNotEmpty() && switches.askToRead == AskToRead.OncePerChat
        val question = if (forChat) Asking.readAll() else plan.question
        if (agreed != null && agreed != question) throw DoorError(DoorError.CHANGED, "It is no longer what the user said yes to. Nothing was done. Look it up again.")
        if (agreed == null && needsYes(asked, forChat)) return Question(codes.make(asked.tool, asked.values, question), question)
        if (agreed != null && forChat) readers.allow(asked.chat)
        return plan.act()
    }

    private fun needsYes(asked: Asked, forChat: Boolean): Boolean = when {
        asked.consent is Consent.Given -> false
        !asked.tool.readOnly -> true
        forChat -> !readers.may(asked.chat)
        else -> switches.askToRead != AskToRead.Never
    }
}
