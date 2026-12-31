package io.github.abnormisdictum.maildaemon

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.abnormisdictum.maildaemon.data.Condition
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.Rule
import io.github.abnormisdictum.maildaemon.push.Notifications
import io.github.abnormisdictum.maildaemon.push.Push
import io.github.abnormisdictum.maildaemon.ui.AppModel
import io.github.abnormisdictum.maildaemon.ui.BlockedScreen
import io.github.abnormisdictum.maildaemon.ui.LoginScreen
import io.github.abnormisdictum.maildaemon.ui.MailDaemonTheme
import io.github.abnormisdictum.maildaemon.ui.Page
import io.github.abnormisdictum.maildaemon.ui.PushChecks
import io.github.abnormisdictum.maildaemon.ui.Screen
import io.github.abnormisdictum.maildaemon.ui.ServerScreen
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import io.github.abnormisdictum.maildaemon.update.GitHub
import io.github.abnormisdictum.maildaemon.update.Installer
import io.github.abnormisdictum.maildaemon.update.Releases
import io.github.abnormisdictum.maildaemon.update.Updates
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app against a fake MailDaemon server on the phone itself: the list's
 * group counts must come from the server and stay put when groups are
 * folded, and a long HTML message must scroll to its end. Screenshots go
 * to the app's external files (shots/), which CI keeps.
 */
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:org.junit.Rule
    val compose = createEmptyComposeRule()

    private val server = MockWebServer()
    private val requests = CopyOnWriteArrayList<String>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun json(body: String, cookie: String? = null): MockResponse {
        val b = MockResponse.Builder().code(200).setHeader("Content-Type", "application/json").body(body)
        if (cookie != null) b.setHeader("Set-Cookie", cookie)
        return b.build()
    }

    private fun msg(id: String, subject: String, starred: Boolean = false, importance: Int = 0, box: String = "b1") =
        """{"id":"$id","account_id":"a1","mailbox_id":"$box","subject":"$subject","from_name":"Klarna","from_address":"noreply@klarna.example",
            "date":"2026-12-07T10:00:00Z","snippet":"A short preview","seen":false,"starred":$starred,"importance":$importance,"tags":[]}"""

    private fun list(total: Int, vararg msgs: String) = json("""{"messages":[${msgs.joinToString(",")}],"next":"","total":$total}""")

    private val tallHtml: String = buildString {
        append("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\">")
        // The message's own styles fight scrolling, as real newsletters do.
        append("<style>html,body{height:100%!important;margin:0} body{overflow:auto} .wrap{min-height:100vh;padding:20px}</style>")
        append("<style>html:root{height:auto!important;min-height:0!important;max-height:none!important;overflow-y:auto!important;overflow-x:auto!important}")
        append("html:root>body{height:auto!important;min-height:0!important;max-height:none!important;overflow:visible!important;position:static!important}</style>")
        append("</head><body style=\"height:100%\"><div class=\"wrap\"><h1>Payment in progress</h1>")
        for (i in 0 until 80) append("<p>Order line $i: Husdata H66 gateway, 1 pc.</p>")
        append("<p>END OF MESSAGE</p></div></body></html>")
    }

    /** Why activities ended, for the message of a test that fails: a new one starts without what the old one held. */
    private val ended = CopyOnWriteArrayList<String>()
    private val watcher = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityDestroyed(activity: Activity) {
            ended += if (activity.isChangingConfigurations) "made anew for 0x" + Integer.toHexString(activity.changingConfigurations) else "finished"
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) {}
        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
    }

    @Before
    fun start() {
        MailDaemonApp.from(context).registerActivityLifecycleCallbacks(watcher)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.url
                val path = url.encodedPath.removePrefix("/api/v1")
                requests += "${request.method} $path?${url.encodedQuery.orEmpty()}"
                if (path == "/mail/messages/bulk") requests += "BODY " + request.body?.utf8().orEmpty()
                return when {
                    path == "/latest" -> json("""{"tag_name":"v9.9","assets":[{"name":"maildaemon-9.9.apk","size":6,
                        "browser_download_url":"http://127.0.0.1:${server.port}/new.apk","digest":"sha256:${"ab".repeat(32)}"}]}""")
                    path == "/new.apk" -> json("no apk")
                    path == "/bootstrap" -> json("""{"setup_required":false,"instance_name":"Test server","sso":false}""")
                    path == "/auth/login" -> json("""{"mfa_required":false}""", "md_session=s1; Path=/; HttpOnly")
                    path == "/me" -> json("""{"user":{"id":"u1","tenant_id":"t1","tenant_name":"Org","email":"pat@x.test","name":"Pat","role":"user"}}""")
                    path == "/mail/accounts" -> json("""[{"id":"a1","name":"Work","email":"work@x.test"},{"id":"a2","name":"Home","email":"home@x.test"}]""")
                    path == "/mail/mailboxes" -> json(
                        """[{"id":"b1","account_id":"a1","name":"INBOX","role":"inbox","total":8,"unseen":3},
                            {"id":"b2","account_id":"a2","name":"INBOX","role":"inbox","total":0,"unseen":0},
                            {"id":"b3","account_id":"a1","name":"Archive","role":"archive","total":0,"unseen":0}]""",
                    )
                    path == "/mail/messages/bulk" -> json("""{"done":1,"failed":[]}""")
                    path == "/mail/spam" -> json("""{"enabled":true,"threshold":90,"action":"junk","mark_read":false,"trust_known":true,
                        "learn_folders":true,"use_ai":false,"ai_available":false,"learned":{"spam":12,"good":40}}""")
                    path == "/mail/rules" -> json(
                        """[{"id":"r1","name":"Bills","description":"Star bills","conditions":[],"actions":[{"type":"star"}]},
                            {"id":"r2","name":"Pest","description":"Always spam","conditions":[],"actions":[{"type":"spam"}]}]""",
                    )
                    path == "/mail/tags" -> json("[]")
                    path == "/ai/status" -> json("""{"available":false}""")
                    path == "/me/push" -> json("""{"available":false,"reason":"Off in this test."}""")
                    path == "/mail/messages" -> when {
                        url.queryParameter("mailbox") == "b2" -> list(0)
                        url.queryParameter("starred") == "1" -> list(2, msg("s1", "Starred one", starred = true), msg("s2", "Starred two", starred = true))
                        url.queryParameter("importance") == "1" -> list(1, msg("i1", "Important one", importance = 1))
                        url.queryParameter("importance") == "-1" -> list(0)
                        else -> list(5, msg("m-tall", "Payment in progress"), msg("o2", "Other two"), msg("o3", "Other three"),
                            msg("o4", "Other four"), msg("o5", "Other five"))
                    }
                    path == "/mail/messages/m-tall" && request.method == "GET" -> json(
                        """{"id":"m-tall","account_id":"a1","mailbox_id":"b1","subject":"Payment in progress","from_name":"Klarna",
                            "from_address":"noreply@klarna.example","date":"2026-12-07T10:00:00Z","seen":true,"view":{"format":"html"},
                            "text_body":"Payment in progress","addresses":[{"field":"to","name":"","address":"pat@x.test"}],"parts":[]}""",
                    )
                    path == "/mail/messages/s1" && request.method == "GET" -> json(
                        """{"id":"s1","account_id":"a1","mailbox_id":"b1","subject":"Starred one","from_name":"Klarna","from_address":"noreply@klarna.example",
                            "date":"2026-12-07T10:00:00Z","seen":true,"starred":true,"view":{"format":"text"},"text_body":"Only text"}""",
                    )
                    path == "/mail/messages/m-spam" && request.method == "GET" -> json(
                        """{"id":"m-spam","account_id":"a1","mailbox_id":"b1","subject":"You have won a prize that is far too good to be true, claim it today",
                            "from_name":"Casino Royal Customer Service","from_address":"win@casino-royal-promotions.example","date":"2026-12-07T10:00:00Z",
                            "seen":true,"importance":1,"tags":["finance","newsletter","to read"],"view":{"format":"html","remote":12,"trackers":3},"text_body":"Claim",
                            "spam":true,"spam_by":"filter","spam_score":97,"spam_reasons":["the sender's address failed the check against forgery (DMARC)","the subject shouts"],
                            "addresses":[{"field":"to","name":"","address":"pat@x.test"}],
                            "parts":[{"id":"p1","path":"2","content_type":"application/pdf","disposition":"attachment","filename":"the-prize-you-have-won.pdf","content_size":120000}]}""",
                    )
                    path == "/mail/messages/m-note" && request.method == "GET" -> json(
                        """{"id":"m-note","account_id":"a1","mailbox_id":"b1","subject":"Hello","from_name":"Anna",
                            "from_address":"anna@x.test","date":"2026-12-07T10:00:00Z","seen":false,"view":{"format":"text"},
                            "text_body":"Hi Pat","addresses":[{"field":"to","name":"","address":"pat@x.test"}],"parts":[]}""",
                    )
                    path == "/mail/messages/m-tall/html" -> MockResponse.Builder().code(200).setHeader("Content-Type", "text/html; charset=utf-8").body(tallHtml).build()
                    path.startsWith("/mail/messages/") -> json("{}")
                    else -> MockResponse.Builder().code(404).setHeader("Content-Type", "application/problem+json")
                        .body("""{"status":404,"title":"Not found"}""").build()
                }
            }
        }
        server.start()
        context.getSharedPreferences("maildaemon", 0).edit().clear()
            .putString("server_url", "http://127.0.0.1:${server.port}").putBoolean("allow_http", true)
            .putStringSet("collapsed_groups", emptySet()).commit()
    }

    @After
    fun stop() {
        MailDaemonApp.from(context).unregisterActivityLifecycleCallbacks(watcher)
        server.close()
    }

    private fun shot(name: String) {
        val bmp: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Waits for cond; on a timeout keeps a screenshot and says what the
     * screen held and which requests the fake server saw. */
    private fun until(step: String, ms: Long = 15_000, cond: () -> Boolean) {
        try {
            compose.waitUntil(ms) {
                // Between two activities there is no Compose content for a moment.
                try { cond() } catch (e: IllegalStateException) { if (e.message.orEmpty().startsWith("No compose hierarchies")) false else throw e }
            }
        } catch (e: Throwable) {
            shot("fail-$step")
            val screen = runCatching {
                compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
                    .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } }
                    .filter { it.isNotBlank() }.joinToString(" | ")
            }.getOrDefault("(no compose content)")
            throw AssertionError("Timed out at '$step'.\nScreen: $screen\nActivities ended: $ended\nRequests: ${requests.joinToString("; ")}", e)
        }
    }

    private fun waitFor(text: String, ms: Long = 15_000) =
        until("text $text", ms) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun text(node: SemanticsNodeInteraction): String =
        node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    /** Scrolls the list until a message is on the screen, however small that is. */
    private fun reveal(tag: String) {
        compose.onNodeWithTag("message-list").performScrollToNode(hasAnyDescendant(hasTestTag(tag)) or hasTestTag(tag))
    }

    private fun listRequests() = requests.count { it.startsWith("GET /mail/messages?") }

    private fun signIn(): ActivityScenario<MainActivity> {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("Sign in")
        compose.onNode(hasSetTextAction() and hasText("Email")).performTextInput("pat@x.test")
        compose.onNode(hasSetTextAction() and hasText("Password")).performTextInput("secret password")
        // Not a tap: the keyboard, sliding in, moves the button.
        compose.onNode(hasText("Sign in") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        until("list") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "count-Starred"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }

    @Test
    fun groupCountsComeFromTheServerAndStayPut() {
        val scenario = signIn()
        compose.waitForIdle()
        shot("1-all-mail")
        assertEquals("2", text(compose.onNodeWithTag("count-Starred", useUnmergedTree = true)))
        assertEquals("1", text(compose.onNodeWithTag("count-Important", useUnmergedTree = true)))
        assertEquals("5", text(compose.onNodeWithTag("count-Other", useUnmergedTree = true)))
        val before = listRequests()
        assertEquals("one request per group", 4, before)

        for (g in listOf("Starred", "Important", "Other")) compose.onNodeWithTag("group-$g", useUnmergedTree = true).performClick()
        Thread.sleep(3000)
        compose.waitForIdle()
        shot("2-all-folded")
        assertEquals("folding groups must not ask the server again", before, listRequests())
        assertEquals("2", text(compose.onNodeWithTag("count-Starred", useUnmergedTree = true)))
        assertEquals("1", text(compose.onNodeWithTag("count-Important", useUnmergedTree = true)))
        assertEquals("5", text(compose.onNodeWithTag("count-Other", useUnmergedTree = true)))
        scenario.close()
    }

    private fun findWebView(root: View): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findWebView(root.getChildAt(i))?.let { return it }
        return null
    }

    @Test
    fun longMessageScrollsToItsEnd() {
        val scenario = signIn()
        compose.onNodeWithText("Payment in progress").performClick()
        var web: WebView? = null
        until("webview", 20_000) {
            scenario.onActivity { web = findWebView(it.window.decorView) }
            val w = web ?: return@until false
            var ready = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync { ready = w.progress == 100 && w.contentHeight > 0 }
            ready
        }
        Thread.sleep(1000)
        shot("3-message-top")
        var canScroll = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync { canScroll = web!!.canScrollVertically(1) }
        assertTrue("a long message must be scrollable", canScroll)

        // A finger swipe on the message scrolls it. On a busy machine the page
        // can be loaded but not yet listen to fingers, so swipe until it does.
        until("message scrolled by a swipe") {
            compose.onRoot().performTouchInput { swipeUp(startY = bottom - 200f, endY = top + 400f, durationMillis = 300) }
            Thread.sleep(800)
            var scrolled = 0
            InstrumentationRegistry.getInstrumentation().runOnMainSync { scrolled = web!!.scrollY }
            scrolled > 0
        }
        shot("4-message-swiped")

        // And it reaches the end.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { web!!.pageDown(true) }
        until("end of the message") {
            var atEnd = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync { atEnd = !web!!.canScrollVertically(1) }
            atEnd
        }
        shot("5-message-end")
        scenario.close()
    }

    private fun notification(): Notification? = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.firstOrNull { it.id == Notifications.notificationId("m-note") }?.notification

    private fun noteActions(): List<Notification.Action> = notification()?.actions?.toList().orEmpty()

    /** Gone, not only without buttons: it has none either while a delete is under way. */
    private fun isRemoved() = notification() == null

    private fun press(title: String) {
        val a = noteActions().firstOrNull { it.title.toString() == title } ?: error("no button $title in ${noteActions().map { it.title }}")
        a.actionIntent.send()
    }

    @Test
    fun notificationButtonsWork() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        val scenario = signIn()
        val note = Notifications.MailNote("m-note", "Anna", "Hello", "Work", false)
        Notifications.createChannels(context)
        Notifications.post(context, note)
        until("notification buttons") { noteActions().map { it.title.toString() } == listOf("Reply", "Mark as read", "Delete") }

        // Mark as read patches the message and leaves the notification (it is cancelled when done).
        press("Mark as read")
        until("PATCH sent") { requests.any { it.startsWith("PATCH /mail/messages/m-note") } }
        until("notification removed after read") { isRemoved() }

        // Delete asks in a dialog, not in a second notification; cancelling changes nothing.
        Notifications.post(context, note)
        until("buttons again") { noteActions().size == 3 }
        press("Delete")
        waitFor("Delete this message?")
        compose.onNode(hasText("Cancel") and hasClickAction()).performClick()
        until("back to the usual buttons") { noteActions().map { it.title.toString() } == listOf("Reply", "Mark as read", "Delete") }
        assertTrue("cancelling must not delete", requests.none { it.startsWith("DELETE") })

        press("Delete")
        waitFor("Delete this message?")
        compose.onNode(hasText("Delete here") and hasClickAction()).performClick()
        until("DELETE here") { requests.any { it == "DELETE /mail/messages/m-note?from=maildaemon" } }
        until("removed after delete") { isRemoved() }

        Notifications.post(context, note)
        until("buttons 3") { noteActions().size == 3 }
        press("Delete")
        waitFor("Delete this message?")
        compose.onNodeWithText("In MailDaemon and on the server").performClick()
        compose.onNode(hasText("Delete everywhere") and hasClickAction()).performClick()
        until("DELETE everywhere") { requests.any { it == "DELETE /mail/messages/m-note?from=server" } }
        until("removed after delete everywhere") { isRemoved() }

        // Reply opens the app on a reply with the text field ready.
        Notifications.post(context, note)
        until("buttons 4") { noteActions().size == 3 }
        press("Reply")
        until("reply open") { compose.onAllNodes(hasText("Re: Hello")).fetchSemanticsNodes().isNotEmpty() }
        until("body focused") {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes().isNotEmpty()
        }
        shot("6-reply-from-notification")
        until("notification gone after reply") { isRemoved() }
        scenario.close()
    }

    /** Finds a view on the screen, also outside the app, by its text or description. */
    private fun onScreen(text: String): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            n == null -> null
            n.text?.toString() == text || n.contentDescription?.toString() == text -> n
            else -> (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
        }
        return InstrumentationRegistry.getInstrumentation().uiAutomation.windows.firstNotNullOfOrNull { find(it.root) }
    }

    /** Every text and button on the screen, by window, also outside the app. */
    private fun screenDump(): String = buildString {
        fun add(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null) return
            val words = listOfNotNull(n.text, n.contentDescription).joinToString(" / ")
            if (words.isNotBlank()) append("  ".repeat(minOf(depth, 8))).append(words.take(80)).append(if (n.isClickable) " [button]" else "").append('\n')
            for (i in 0 until n.childCount) add(n.getChild(i), depth + 1)
        }
        for (w in InstrumentationRegistry.getInstrumentation().uiAutomation.windows) {
            append("window ${w.type} ${w.title}\n")
            add(w.root, 1)
        }
    }

    /** Pulls the shade down and opens the notification with this text: Android does not always open the first by itself. */
    private fun openNotification(text: String) {
        shell("cmd statusbar expand-notifications")
        Thread.sleep(1_000)
        var node = onScreen(text)
        while (node != null && node.actionList.none { it.id == AccessibilityNodeInfo.ACTION_EXPAND }) node = node.parent
        node?.performAction(AccessibilityNodeInfo.ACTION_EXPAND)
        Thread.sleep(500)
    }

    private fun shell(command: String) =
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()

    @Test
    fun spamButtonOfANotificationMarksTheMessage() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        val scenario = signIn()
        Notifications.createChannels(context)
        context.getSystemService(NotificationManager::class.java).cancelAll() // nothing of other tests above it
        Notifications.post(context, Notifications.MailNote("m-note", "Casino", "You have won", "Work", false))
        until("notification") { noteActions().size == 3 }

        shell("cmd statusbar expand-notifications")
        var button: AccessibilityNodeInfo? = null
        try {
            until("SPAM on the screen", 30_000) {
                button = onScreen("Mark as spam")
                if (button == null) openNotification("You have won")
                button != null
            }
        } catch (e: AssertionError) {
            throw AssertionError("SPAM is not on the screen, which shows:\n${screenDump()}", e)
        } finally {
            shot("8-notification-spam")
        }
        // It is red: look just inside its left edge, beside the text.
        Thread.sleep(1_000) // the panel slides in
        val at = Rect().also { onScreen("Mark as spam")!!.getBoundsInScreen(it) }
        val density = context.resources.displayMetrics.density
        val color = automation.takeScreenshot().getPixel(at.left + (8 * density).toInt(), at.centerY())
        assertTrue("SPAM is red, not #%08x".format(color), Color.red(color) > 150 && Color.green(color) < 90 && Color.blue(color) < 90)
        assertTrue("SPAM can be pressed", onScreen("Mark as spam")!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        until("spam request") { bodies().any { it.contains("\"type\":\"spam\"") && it.contains("m-note") } }
        until("notification gone") { isRemoved() }
        shell("cmd statusbar collapse")
        scenario.close()
    }

    @Test
    fun spamButtonsAndSettings() {
        val scenario = signIn()
        reveal("spam-o2")
        compose.onNodeWithTag("spam-o2").performSemanticsAction(SemanticsActions.OnClick) // a tap could hit the Write button above it
        until("spam from a row") { bodies().any { it.contains("\"type\":\"spam\"") && it.contains("o2") } }

        reveal("swipe-o3")
        compose.onNodeWithTag("swipe-o3", useUnmergedTree = true).performTouchInput { longClick() }
        until("selection bar") { compose.onAllNodes(hasContentDescription("Cancel selection")).fetchSemanticsNodes().isNotEmpty() }
        shot("9-list-with-spam-buttons")
        compose.onNodeWithTag("spam-selection").performClick()
        until("spam from the selection") { bodies().any { it.contains("\"type\":\"spam\"") && it.contains("o3") } }

        compose.onNode(hasContentDescription("Folders")).performClick()
        waitFor("Rules")
        compose.onNodeWithText("Rules").performScrollTo().performClick()
        waitFor("Mail rules")
        waitFor("Filter new mail for spam")
        shot("10-rules")
        compose.onNodeWithText("Mark spam as read").assertExists()
        scenario.close()
    }

    private fun bodies() = requests.filter { it.startsWith("BODY ") }

    @Test
    fun swipeActionsDoWhatSettingsSay() {
        // Defaults: right marks as read, left archives.
        val scenario = signIn()
        reveal("swipe-o2")
        compose.onNodeWithTag("swipe-o2", useUnmergedTree = true).performTouchInput { swipeLeft() }
        until("archive request") { bodies().any { it.contains("\"type\":\"move\"") && it.contains("\"mailbox_id\":\"b3\"") && it.contains("o2") } }
        reveal("swipe-o3")
        compose.onNodeWithTag("swipe-o3", useUnmergedTree = true).performTouchInput { swipeRight() }
        until("read request") { bodies().any { it.contains("\"type\":\"seen\"") && it.contains("o3") } }
        shot("7-after-swipes")
        scenario.close()

        // Changed in Settings: right stars, left deletes (after asking).
        requests.clear()
        context.getSharedPreferences("maildaemon", 0).edit().putString("swipe_right", "star").putString("swipe_left", "delete").commit()
        val again = signInAgain()
        reveal("swipe-o2")
        compose.onNodeWithTag("swipe-o2", useUnmergedTree = true).performTouchInput { swipeRight() }
        until("star request") { bodies().any { it.contains("\"type\":\"star\"") && it.contains("o2") } }
        reveal("swipe-o3")
        compose.onNodeWithTag("swipe-o3", useUnmergedTree = true).performTouchInput { swipeLeft() }
        waitFor("Delete this message?")
        assertTrue("nothing is deleted before the user chooses", bodies().none { it.contains("\"type\":\"delete\"") })
        compose.onNode(hasText("Delete here") and hasClickAction()).performClick()
        until("delete request") { bodies().any { it.contains("\"type\":\"delete\"") && it.contains("\"from_server\":false") && it.contains("o3") } }
        again.close()
    }

    // ---- layout ----

    /** Runs a shell command to its end. */
    private fun shellWait(command: String) {
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes() }
    }

    /**
     * Looks at everything on the screen, also below the fold, and notes what
     * is badly laid out: a button's label on two lines or cut off, something
     * wider than the screen, or a touch area under 44 dp. Every text and
     * button is logged with its place, so a layout can be read from the log.
     */
    private fun audit(screen: String, problems: MutableList<String>) {
        compose.waitForIdle()
        shot("layout-$screen")
        val nodes = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            nodes.first().let { Log.i("LayoutAudit", "SIZE $screen %.0f x %.0f".format(it.size.width / it.layoutInfo.density.density, it.size.height / it.layoutInfo.density.density)) }
            for (n in nodes) {
                val up = generateSequence(n) { it.parent }.toList()
                val d = n.layoutInfo.density.density
                val at = n.positionInRoot
                val words = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
                val press = n.config.getOrNull(SemanticsActions.OnClick) != null
                fun problem(what: String) { problems += "$screen: $what: “${words ?: n.config.getOrNull(SemanticsProperties.TestTag)}”" }

                val results = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                val text = results.firstOrNull()
                if (words != null || press) {
                    Log.i("LayoutAudit", "$screen|%.0f|%.0f|%.0f|%.0f|%s|%s|%.0f|%d".format(at.x / d, at.y / d, n.size.width / d, n.size.height / d,
                        if (press) "press" else if (text != null) "text" else "icon", (words ?: "").take(70).replace('\n', ' '),
                        text?.let { it.layoutInput.style.fontSize.value } ?: 0f, text?.lineCount ?: 0))
                }
                val button = up.any { it.config.getOrNull(SemanticsProperties.Role) == Role.Button || it.config.getOrNull(SemanticsProperties.TestTag) == "segments" }
                if (text != null && button && text.lineCount > 1) problem("a button's label is on ${text.lineCount} lines")
                val cut = text != null && (text.isLineEllipsized(0) || text.getLineRight(0) - text.getLineLeft(0) > n.size.width + 1)
                if (cut && button && words?.contains(".pdf") == false) problem("a button's label is cut off")
                if (!words.isNullOrBlank() && text != null && at.x >= 0 && (n.size.height < 2 || n.size.width < 2)) problem("squeezed to nothing")
                val scrolls = up.any { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }
                if (words != null && !scrolls && at.x + n.size.width > up.last().size.width + 1) problem("wider than the screen")
                val whole = n.boundsInRoot.height >= n.size.height - 1 && n.boundsInRoot.width >= n.size.width - 1
                val touch = n.touchBoundsInRoot
                if (press && whole && (touch.height < 43.5f * d || touch.width < 43.5f * d)) problem("a touch area of %.0f by %.0f dp".format(touch.width / d, touch.height / d))
            }
        }
    }

    private fun ActivityScenario<MainActivity>.go(screen: Screen) = onActivity { a ->
        val m = ViewModelProvider(a)[AppModel::class.java]
        while (m.stack.size > 1) m.back()
        m.navigate(screen)
    }

    /** A device by the size of its window: the emulator's screen, turned and with its pixels counted differently. */
    private class Device(val name: String, val density: Int, val font: String = "1.0", val turned: Boolean = false, val panes: Boolean = false, val folders: Boolean = false)

    private val devices = listOf(
        Device("usual", 480),
        Device("small", 540, "1.3"),
        Device("tiny", 617),
        Device("huge-text", 480, "2.0"),
        Device("phone-turned", 420, turned = true),
        Device("tablet-upright", 216),
        Device("unfolded", 203, panes = true),
        Device("tablet", 240, turned = true, panes = true, folders = true),
    )

    private fun become(d: Device) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.setRotation(if (d.turned) UiAutomation.ROTATION_FREEZE_90 else UiAutomation.ROTATION_FREEZE_0)
        shellWait("wm size 1080x1920")
        shellWait("wm density ${d.density}")
        shellWait("settings put system font_scale ${d.font}")
        Thread.sleep(2_500)
    }

    private fun becomeItselfAgain() {
        shellWait("settings put system font_scale 1.0")
        shellWait("wm density reset")
        shellWait("wm size reset")
        InstrumentationRegistry.getInstrumentation().uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        InstrumentationRegistry.getInstrumentation().uiAutomation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        Thread.sleep(2_000)
    }

    private fun isShown(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** What is being written or read stays when the device is turned, folded or resized. */
    @Test
    fun turningAndFoldingLoseNothing() {
        val scenario = signIn()
        try {
            scenario.go(Screen.Compose())
            waitFor("Subject")
            compose.onNode(hasSetTextAction() and hasText("Subject")).performTextInput("Half written")
            for (d in devices.filter { it.name in setOf("phone-turned", "unfolded", "tablet", "usual") }) {
                become(d)
                waitFor("Half written")
            }
            scenario.go(Screen.Message("m-spam"))
            waitFor("Marked as spam")
            for (d in devices.filter { it.name in setOf("unfolded", "phone-turned", "tablet") }) {
                become(d)
                waitFor("Marked as spam")
                until("list beside the message on ${d.name}, ${d.panes}") { d.panes == isShown(hasTestTag("message-list")) }
            }
            // On the tablet another message takes the open one's place, and closing it leaves the list.
            compose.onNodeWithText("Starred one").performClick()
            until("the other message") { isShown(hasText("Only text")) && !isShown(hasText("Marked as spam")) }
            scenario.onActivity { a -> assertEquals(2, ViewModelProvider(a)[AppModel::class.java].stack.size) }
        } finally {
            becomeItselfAgain()
        }
        scenario.close()
    }

    /** The user is asked about a new version, is left alone after a no, and a file that GitHub did not promise is never installed. */
    @Test
    fun offersUpdatesAndRefusesAWrongFile() {
        val app = MailDaemonApp.from(context)
        val github = "http://127.0.0.1:${server.port}"
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.updates = Updates(app.store, app.scope, Releases("1.0", "$github/latest", github), GitHub { true }, Installer(app))
        }
        app.store.lookEvery = 60
        app.store.nextLook = 0
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("Version 9.9 is here")
        shot("update")
        compose.onNodeWithText("Update").performClick()
        waitFor("Try again")
        assertTrue(app.packageManager.packageInstaller.mySessions.isEmpty())
        compose.onNodeWithText("Not today").performClick()
        until("no question") { !isShown(hasText("Version 9.9 is here")) }
        assertTrue(app.store.nextLook > System.currentTimeMillis() + 23 * 60 * 60_000L)
        scenario.close()
    }

    /** Looking for new versions is off at first, happens every hour once it is on, or as often as the user likes. */
    @Test
    fun theUserChoosesHowOftenToLookForUpdates() {
        val app = MailDaemonApp.from(context)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.updates = Updates(app.store, app.scope, Releases("99.0", "http://127.0.0.1:${server.port}/latest"), GitHub { true }, Installer(app))
        }
        app.store.lookEvery = 0
        val scenario = signIn()
        scenario.go(Screen.Settings)
        waitFor("Look for new versions")
        compose.onNodeWithText("Look for new versions").performScrollTo().performClick()
        until("every hour") { app.store.lookEvery == 60 }
        compose.onNodeWithText("Every hour").performScrollTo().performClick()
        waitFor("Every 5 days")
        shot("update-times")
        compose.onNodeWithText("Every 5 days").performScrollTo().performClick()
        until("every 5 days") { app.store.lookEvery == 5 * 24 * 60 }
        compose.onNodeWithText("Every 5 days").performScrollTo().performClick()
        waitFor("Never")
        compose.onNodeWithText("Never").performScrollTo().performClick()
        until("never") { app.store.lookEvery == 0 }
        scenario.close()
    }

    /** Android makes the screen anew for some changes no app can opt out of, such as new wallpaper colours. */
    @Test
    fun aHalfWrittenMessageSurvivesANewActivity() {
        val scenario = signIn()
        scenario.go(Screen.Compose())
        waitFor("Subject")
        compose.onNode(hasSetTextAction() and hasText("Subject")).performTextInput("Half written")
        waitFor("Half written")
        scenario.recreate()
        waitFor("Half written")
        scenario.close()
    }

    /** Every screen, on phones, foldables and tablets, upright and turned, with small and large text. */
    @Test
    fun everyScreenIsWellLaidOut() {
        val problems = mutableListOf<String>()
        val filled = Rule(
            id = "r1", name = "Newsletters", conditions = listOf(Condition("from", "not_contains", "news@"), Condition("importance", "is", "1"), Condition("folder", "is", "b3")),
            actions = listOf(MailAction("tag", tags = listOf("news")), MailAction("move"), MailAction("delete", fromServer = false)),
        )
        try {
            for (device in devices) {
                val name = device.name
                become(device)
                var scenario = if (name == "usual") signIn() else signInAgain()
                audit("$name-list", problems)
                if (device.panes != isShown(hasText("Choose a message to read it here."))) problems += "$name: the reading pane is ${if (device.panes) "missing" else "there"}"
                if (device.folders == isShown(hasContentDescription("Folders"))) problems += "$name: the folders are ${if (device.folders) "not always there" else "out of reach"}"
                for ((title, screen, sign) in listOf(
                    Triple("message", Screen.Message("m-spam"), "Not spam"),
                    Triple("rules", Screen.Rules, "Filter new mail for spam"),
                    Triple("spam-rule", Screen.RuleEdit(Rule(conditions = listOf(Condition()), actions = listOf(MailAction("spam")))), "Never spam"),
                    Triple("rule", Screen.RuleEdit(filled), "Newsletters"),
                    Triple("settings", Screen.Settings, "Swipe right"),
                    Triple("deeds", Screen.Deeds, "What it did"),
                    Triple("compose", Screen.Compose(), "Subject"),
                    Triple("ask", Screen.Ask(), "Ask about your mail"),
                )) {
                    scenario.go(screen)
                    waitFor(sign)
                    audit("$name-$title", problems)
                }
                scenario.onActivity { a -> ViewModelProvider(a)[AppModel::class.java].let { m -> while (m.stack.size > 1) m.back() } }
                until("the list again") { compose.onAllNodes(hasContentDescription("Filter, sort and group")).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(hasContentDescription("Filter, sort and group")).performClick()
                waitFor("Show only")
                audit("$name-filter", problems)
                scenario.close()
                scenario = signInAgain()
                compose.onNodeWithText("Starred one").performTouchInput { longClick() }
                until("the selection bar") { compose.onAllNodes(hasContentDescription("Cancel selection")).fetchSemanticsNodes().isNotEmpty() }
                audit("$name-selection", problems)
                compose.onNode(hasContentDescription("Delete")).performClick()
                waitFor("Delete here")
                audit("$name-delete", problems)
                compose.onNode(hasText("Cancel") and hasClickAction()).performClick()

                compose.onNode(hasContentDescription("Cancel selection")).performClick()
                if (!device.folders) {
                    compose.onNode(hasContentDescription("Folders")).performClick()
                    Thread.sleep(800)
                    audit("$name-drawer", problems)
                }

                // Screens of states the fake server is not in.
                fun show(title: String, sign: String, content: @Composable (AppModel) -> Unit) {
                    scenario.onActivity { a ->
                        val m = ViewModelProvider(a)[AppModel::class.java]
                        a.setContent { MailDaemonTheme(m.theme) { Surface { content(m) } } }
                    }
                    waitFor(sign)
                    audit("$name-$title", problems)
                }
                show("server", "Connect to MailDaemon") { ServerScreen(it) }
                show("login", "Password") { LoginScreen(it) }
                show("blocked", "Almost there") { BlockedScreen(it, "Your organization requires two-step sign-in. Set it up in the web app first.") }
                show("push", "Registered with MailDaemon") { PushSample() }
                scenario.close()
            }
        } finally {
            problems.distinct().forEach { Log.i("LayoutAudit", "PROBLEM $it") }
            becomeItselfAgain()
        }
        assertTrue("Layout problems:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }

    /** A second launch of the app, signed in by the session from the first. */
    private fun signInAgain(): ActivityScenario<MainActivity> {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        until("list") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "count-Starred"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }
}

/** The notification checks with everything they can say, which needs a push app to happen. */
@Composable
private fun PushSample() {
    val state = Push.State(
        wanted = true, status = "Not registered.", distributor = "ntfy", distributorPackage = "io.heckel.ntfy", endpointHost = "ntfy.sh",
        gateways = listOf("https://push.example.org"), problem = "ntfy uses ntfy.sh, but your organization uses https://push.example.org.", fix = Push.Fix.SetDistributorServer,
    )
    Page(PaddingValues(top = 32.dp)) {
        PushChecks(state, allowed = true, distributors = listOf("io.heckel.ntfy"), topics = "automatic", onChoose = {}, onRetry = {}, onOpenDistributor = { true }, onNotice = {})
    }
}
