package io.github.abnormisdictum.maildaemon.door

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.view.View.MeasureSpec
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.AppStore
import io.github.abnormisdictum.maildaemon.web.ServerOnlyClient
import io.github.abnormisdictum.maildaemon.web.open
import io.github.abnormisdictum.maildaemon.web.restrict
import io.github.abnormisdictum.maildaemon.web.webViewAvailable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

/** The pictures of a page, top to bottom, and whether the page was longer than they show. */
class Pictures(val files: List<ParcelFileDescriptor>, val cut: Boolean)

/** Draws a page of the server as pictures, in a WebView nobody sees. One page at a time, for the memory it takes. */
class MailPictures(private val context: Context, private val api: Api, private val store: AppStore) {
    private val one = Mutex()

    suspend fun of(page: String): Pictures = one.withLock {
        if (!webViewAvailable(context)) throw failed("This phone has no WebView to draw the mail with.")
        withContext(Dispatchers.Main) { draw(page) }
    }

    private suspend fun draw(page: String): Pictures {
        val view = WebView(context)
        try {
            view.restrict()
            load(view, page)
            val height = layOut(view)
            return Pictures(tops(height).map { top -> save(piece(view, top, height)) }, cut = height > MAX_PIECES * PIECE_HEIGHT)
        } finally {
            view.destroy()
        }
    }

    private suspend fun load(view: WebView, page: String) {
        val loaded = CompletableDeferred<Unit>()
        view.webViewClient = Loading(store.serverUrl, loaded)
        size(view, PIECE_HEIGHT)
        view.open(api, store.serverUrl, api.url(page))
        try {
            withTimeout(LOAD_MS) { loaded.await() }
        } catch (e: TimeoutCancellationException) {
            throw failed("The mail took too long to draw.")
        }
    }

    /** Makes the view as tall as the mail, up to what is drawn, and tells how tall the mail is. */
    private suspend fun layOut(view: WebView): Int {
        val height = settledHeight(view)
        size(view, height.coerceAtMost(MAX_PIECES * PIECE_HEIGHT))
        delay(SETTLE_MS) // the page is laid out again, in another process
        return height
    }

    /** The page's height is known some moments after it has loaded: once two looks agree. */
    private suspend fun settledHeight(view: WebView): Int {
        var last = 0
        repeat(LOOKS) {
            delay(SETTLE_MS)
            view.measure(exactly(width), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val now = view.measuredHeight
            if (now > 0 && now == last) return now
            last = now
        }
        return if (last > 0) last else throw failed("The mail could not be drawn.")
    }

    private val width = (WIDTH_DP * context.resources.displayMetrics.density).toInt().coerceAtMost(MAX_WIDTH)

    private fun size(view: WebView, height: Int) {
        view.measure(exactly(width), exactly(height))
        view.layout(0, 0, width, height)
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    private fun piece(view: WebView, top: Int, height: Int): Bitmap {
        val picture = Bitmap.createBitmap(width, PIECE_HEIGHT.coerceAtMost(height - top), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(Color.WHITE)
        canvas.translate(0f, -top.toFloat())
        view.draw(canvas)
        return picture
    }

    /** The file is deleted at once: only who holds the open file can still read it. */
    private suspend fun save(picture: Bitmap): ParcelFileDescriptor = withContext(Dispatchers.IO) {
        val file = File.createTempFile("mail", ".jpg", context.cacheDir)
        try {
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            file.delete()
            picture.recycle()
        }
    }

    /** Tells when the page has loaded, or why it did not. */
    private class Loading(server: String, private val loaded: CompletableDeferred<Unit>) : ServerOnlyClient(server) {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun onPageFinished(view: WebView, url: String) {
            loaded.complete(Unit)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) loaded.completeExceptionally(DoorError(DoorError.OFFLINE, "Cannot reach the server. Check your connection."))
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame) loaded.completeExceptionally(failed("The server did not give the mail (HTTP ${response.statusCode})."))
        }

        /** Without this answer Android would end the whole app with the page. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            loaded.completeExceptionally(failed("The mail could not be drawn."))
            return true
        }
    }

    companion object {
        const val PIECE_HEIGHT = 1600
        const val MAX_PIECES = 5
        private const val WIDTH_DP = 412
        private const val MAX_WIDTH = 1080
        private const val QUALITY = 85
        private const val LOAD_MS = 25_000L
        private const val SETTLE_MS = 250L
        private const val LOOKS = 12

        /** Where each piece of a page of this height begins. */
        fun tops(height: Int): List<Int> = (0 until height step PIECE_HEIGHT).take(MAX_PIECES)

        private fun failed(message: String) = DoorError(DoorError.FAILED, message)
    }
}
