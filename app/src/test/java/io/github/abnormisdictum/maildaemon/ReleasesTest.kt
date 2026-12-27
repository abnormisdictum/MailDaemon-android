package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.update.Release
import io.github.abnormisdictum.maildaemon.update.Releases
import io.github.abnormisdictum.maildaemon.update.UpdateProblem
import io.github.abnormisdictum.maildaemon.update.isNewer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    private val files = "https://github.com/abnormisdictum/maildaemon-android/releases/download/v1.0.10/"
    private val print = "ab".repeat(32)
    private val name = "maildaemon-1.0.10.apk"

    private fun asset(name: String, link: String = "$files$name", digest: String = "\"sha256:$print\"") = """{"name":"$name","browser_download_url":"$link","size":42,"digest":$digest}"""

    private fun newer(current: String, vararg assets: String) = Releases(current).newer("""{"tag_name":"v1.0.10","assets":[${assets.joinToString()}]}""")

    @Test
    fun offersANewerVersionAndNeverTheDebugFile() =
        assertEquals(Release("1.0.10", files + name, 42, print), newer("1.0.9", asset("maildaemon-1.0.10-debug.apk"), asset(name)))

    @Test
    fun offersNothingWhenThisIsTheNewestOrALaterVersion() {
        assertNull(newer("1.0.10"))
        assertNull(newer("1.1"))
    }

    @Test
    fun refusesWhatComesFromElsewhereOrCannotBeChecked() {
        listOf(asset("SHA256SUMS"), asset(name, link = "https://evil.example/$name"), asset(name, digest = "null"), asset(name, digest = "\"md5:12\""))
            .forEach { assertThrows(it, UpdateProblem::class.java) { newer("1.0.9", it) } }
    }

    @Test
    fun comparesVersionsNumberByNumber() {
        for ((one, other) in listOf("0.2.10" to "0.2.9", "1.0" to "0.9.9", "1.0.1" to "1.0")) {
            assertTrue(isNewer(one, other))
            assertFalse(isNewer(other, one))
        }
        assertFalse(isNewer("1.0", "1.0.0"))
    }
}
