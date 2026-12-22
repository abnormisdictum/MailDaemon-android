package io.github.abnormisdictum.maildaemon

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.ui.Hinge
import io.github.abnormisdictum.maildaemon.ui.Panes
import io.github.abnormisdictum.maildaemon.ui.panesFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanesTest {
    private fun panes(width: Int, height: Int, hinge: Hinge? = null) = panesFor(DpSize(width.dp, height.dp), hinge)

    @Test
    fun phonesShowOneScreenAtATimeEitherWayUp() {
        assertNull(panes(360, 780))
        assertNull(panes(915, 412))
        assertNull(panes(280, 653))
    }

    @Test
    fun wideWindowsShowTheListBesideTheMessage() {
        assertNull(panes(800, 1280))
        assertEquals(Panes(360.dp), panes(852, 883))
        assertEquals(Panes(360.dp, folders = true), panes(1280, 800))
        assertEquals(Panes(412.dp, folders = true), panes(1920, 1080))
    }

    @Test
    fun aFoldDividesTheWindowWhereItIs() {
        assertEquals(Panes(350.dp, 0.dp), panes(700, 850, Hinge(350.dp, 350.dp)))
        assertEquals(Panes(540.dp, 34.dp), panes(1114, 720, Hinge(540.dp, 574.dp)))
        assertNull("halves too narrow to use", panes(500, 850, Hinge(250.dp, 250.dp)))
    }
}
