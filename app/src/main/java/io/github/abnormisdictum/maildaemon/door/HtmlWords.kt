package io.github.abnormisdictum.maildaemon.door

import android.text.Html

/** The words of an HTML mail, without its styling. Nothing is loaded for it: pictures are left out. */
object HtmlWords {
    private val unseen = Regex("(?is)<head\\b.*?</head\\s*>|<style\\b.*?</style\\s*>|<!--.*?-->")
    private val picture = "\uFFFC"
    private val gaps = Regex("\\s*\\n\\s*\\n\\s*")

    fun of(html: String): String =
        Html.fromHtml(html.replace(unseen, ""), Html.FROM_HTML_MODE_LEGACY).toString().replace(picture, "").replace(gaps, "\n\n").trim()
}
