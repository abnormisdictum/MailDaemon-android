package io.github.abnormisdictum.maildaemon.data

/** A conversation: the messages of one thread that are in the list, in the list's order. */
data class MailThread(val messages: List<MessageSummary>) {
    val head: MessageSummary get() = messages.first()
    val count: Int get() = messages.size
    val unread: Boolean get() = messages.any { !it.seen }
    val ids: List<String> get() = messages.map { it.id }
}

private val replyPrefix = Regex("""^\s*(re|fwd?|fw|aw|wg|sv|vs|antw|tr|rv)(\[\d+])?\s*:\s*""", RegexOption.IGNORE_CASE)
private val angleId = Regex("""<([^<>\s]+)>""")
private val spaces = Regex("""\s+""")

/** The subject without Re:/Fwd: prefixes, for matching replies to what they answer. */
fun baseSubject(s: String): String {
    var t = s
    while (true) {
        val n = t.replaceFirst(replyPrefix, "")
        if (n == t) break
        t = n
    }
    return t.trim().replace(spaces, " ").lowercase()
}

private fun isReply(s: String) = replyPrefix.containsMatchIn(s)

private fun ids(s: String): List<String> {
    val found = angleId.findAll(s).map { it.groupValues[1].lowercase() }.toList()
    if (found.isNotEmpty()) return found
    return s.split(spaces).filter { it.isNotEmpty() }.map { it.lowercase() }
}

/**
 * Groups messages into conversations by their Message-ID, In-Reply-To and
 * References headers (two messages naming the same message are in one thread,
 * even when that message is not in the list); a reply with the same subject as
 * another message of the account joins it when the headers are missing.
 * Threads keep the order of their first message in [list].
 */
fun buildThreads(list: List<MessageSummary>): List<MailThread> {
    val parent = IntArray(list.size) { it }
    fun find(i: Int): Int {
        var x = i
        while (parent[x] != x) {
            parent[x] = parent[parent[x]]
            x = parent[x]
        }
        return x
    }
    fun union(a: Int, b: Int) {
        val x = find(a)
        val y = find(b)
        if (x != y) parent[maxOf(x, y)] = minOf(x, y)
    }

    val firstWith = HashMap<String, Int>()
    for ((i, m) in list.withIndex()) {
        val names = LinkedHashSet<String>()
        names.addAll(ids(m.messageId)); names.addAll(ids(m.inReplyTo)); names.addAll(ids(m.references))
        for (n in names) {
            val j = firstWith[n]
            if (j == null) firstWith[n] = i else union(i, j)
        }
    }
    val bySubject = LinkedHashMap<String, MutableList<Int>>()
    for ((i, m) in list.withIndex()) {
        val key = baseSubject(m.subject)
        if (key.isEmpty()) continue
        bySubject.getOrPut(m.accountId + "\u0000" + key) { mutableListOf() }.add(i)
    }
    for (group in bySubject.values) {
        if (group.size < 2 || group.none { isReply(list[it].subject) }) continue
        val replies = group.filter { isReply(list[it].subject) }
        val originals = group.filter { !isReply(list[it].subject) }
        for (r in replies) union(r, group.first())
        if (originals.isNotEmpty() && replies.isNotEmpty()) union(originals.first(), replies.first())
    }

    val order = ArrayList<Int>()
    val groups = HashMap<Int, MutableList<MessageSummary>>()
    for ((i, m) in list.withIndex()) {
        val root = find(i)
        if (root !in groups) order.add(root)
        groups.getOrPut(root) { mutableListOf() }.add(m)
    }
    return order.map { MailThread(groups.getValue(it)) }
}

/** One row of a conversation list: a message, the conversation it belongs to, and whether it is an expanded follower. */
class ThreadRow(val msg: MessageSummary, val thread: MailThread, val child: Boolean) {
    /** The first row of a conversation of several messages stands for all of them. */
    val lead: Boolean get() = thread.count > 1 && !child

    /** The messages that selecting this row selects. */
    val selectIds: List<String> get() = if (lead) thread.ids else listOf(msg.id)
}

/** The rows to show: each conversation's first message, and the others when it is open. */
fun threadRows(threads: List<MailThread>, open: Collection<String>): List<ThreadRow> =
    threads.flatMap { t ->
        if (t.count > 1 && t.head.id in open) t.messages.mapIndexed { i, m -> ThreadRow(m, t, i > 0) } else listOf(ThreadRow(t.head, t, false))
    }
