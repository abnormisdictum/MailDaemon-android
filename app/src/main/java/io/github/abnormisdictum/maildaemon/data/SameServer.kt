package io.github.abnormisdictum.maildaemon.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Whether [url] is on [server]: the same scheme, host and port. Both are read
 * the way the network layer reads them, so letter case and a port that is
 * written out or left to its default do not matter.
 */
fun sameServer(url: String, server: String): Boolean {
    val a = url.toHttpUrlOrNull() ?: return false
    val b = server.toHttpUrlOrNull() ?: return false
    return a.scheme == b.scheme && a.host == b.host && a.port == b.port
}
