package io.github.abnormisdictum.maildaemon

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.CallerCheck
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorError
import io.github.abnormisdictum.maildaemon.door.DoorRequest
import io.github.abnormisdictum.maildaemon.door.McpAnswer
import io.github.abnormisdictum.maildaemon.door.McpDoor
import io.github.abnormisdictum.maildaemon.door.OldCommands
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** The door for LocalAI Launcher: who gets in, when, and what each command does on a fake server. */
@RunWith(AndroidJUnit4::class)
class LauncherDoorTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val app get() = MailDaemonApp.from(context)
    private val authority get() = context.packageName + ".launcher"
    private val server = MockWebServer()
    private val requests = CopyOnWriteArrayList<String>()
    private var losesTheConnection = false

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.removePrefix("/api/v1")
                requests += "${request.method} $path?${request.url.encodedQuery.orEmpty()} ${request.body?.utf8().orEmpty()}"
                return answer(request.method, path)
            }
        }
        server.start()
        context.getSharedPreferences("maildaemon", 0).edit().clear()
            .putString("server_url", "http://127.0.0.1:${server.port}").putBoolean("allow_http", true).commit()
        app.store.session = "s1"
        app.doorSwitches.allOff()
    }

    @After
    fun stop() {
        app.doorSwitches.allOff()
        server.close()
    }

    private fun answer(method: String, path: String): MockResponse = when {
        path == "/mail/send" && losesTheConnection -> MockResponse.Builder().onResponseStart(SocketEffect.ShutdownConnection).build()
        path == "/mail/send" -> json("""{"ok":true,"saved_in":"Sent"}""")
        path == "/mail/accounts" -> json("""[{"id":"a1","name":"Work","email":"work@x.test"}]""")
        path == "/mail/messages/bulk" -> json("""{"done":1,"failed":[]}""")
        path == "/mail/messages" -> json("""{"messages":[{"id":"m1","account_id":"a1","subject":"Hello","from_address":"anna@x.test"}],"next":"n","total":30}""")
        path == "/mail/messages/m1" && method == "GET" -> json("""{"id":"m1","message_id":"<1@x>","references":"<0@x>","text_body":"Hi Pat"}""")
        path == "/mail/messages/m1" -> json("{}")
        path == "/mail/messages/m2" -> json("""{"id":"m2","text_body":"  ","view":{"format":"html"}}""")
        path == "/mail/messages/m3" -> json("""{"id":"m3","text_body":"Sale","view":{"format":"html"},"parts":[{"id":"p1","content_type":"text/html"}]}""")
        path == "/mail/messages/m3/html" -> MockResponse.Builder().code(200).setHeader("Content-Type", "text/html; charset=utf-8").body(
            "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width\"><style>body{margin:0}div{height:900px}</style></head>" +
                "<body><div style=\"background:#f00\"></div><div style=\"background:#00f\"></div></body></html>",
        ).build()
        path == "/mail/messages/m2/html" -> MockResponse.Builder().code(200).setHeader("Content-Type", "text/html; charset=utf-8").body(
            "<html><head><title>T</title><style>p{color:red}</style></head><body><style>.a{}</style><!-- note --><p>Your order</p><img src=\"/x\"><p>Ships &amp; arrives Monday</p></body></html>",
        ).build()
        else -> MockResponse.Builder().code(404).body("""{"status":404,"title":"Not found"}""").build()
    }

    private fun json(body: String) = MockResponse.Builder().code(200).setHeader("Content-Type", "application/json").body(body).build()

    private fun requestId() = UUID.randomUUID().toString()

    /** A message as the launcher sends it, answered as at the door once the caller is known. */
    private fun ask(method: String, params: String, vararg on: DoorAbility): McpAnswer {
        val meta = """"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{},"io.github.abnormisdictum/requestId":"yes-1"}"""
        val door = McpDoor("1", on.toSet()) { tool, values, id -> app.doorCommands.run(tool, values, on.toSet(), id) }
        return runBlocking { door.answer("""{"jsonrpc":"2.0","id":1,"method":"$method","params":{$params$meta}}""") }
    }

    private fun run(command: String, request: String, vararg on: DoorAbility): JsonObject =
        runBlocking { app.doorCommands.run(command, DoorRequest.parse(request), on.toSet(), requestId()).words }

    private fun refusal(command: String, request: String, vararg on: DoorAbility): String =
        assertThrows(DoorError::class.java) { run(command, request, *on) }.code

    @Suppress("DEPRECATION")
    private fun door() = context.packageManager.resolveContentProvider(authority, 0)

    @Test
    fun theDoorIsShutUntilASwitchIsOn() {
        assertNull(door())
        app.doorSwitches.set(DoorAbility.Read, true)
        assertNotNull(door())
        assertEquals(setOf(DoorAbility.Read), app.doorSwitches.on)
        app.doorSwitches.set(DoorAbility.Read, false)
        assertNull(door())
    }

    @Test
    fun anotherAppIsTurnedAwayAtAnOpenDoor() {
        app.doorSwitches.set(DoorAbility.Read, true)
        for (method in listOf("mcp", "accounts")) {
            assertThrows(SecurityException::class.java) { context.contentResolver.call(Uri.parse("content://$authority"), method, null, null) }
        }
        assertTrue("nothing may reach the server", requests.isEmpty())
    }

    @Test
    fun theLauncherFindsAnOpenDoorByItsAction() {
        fun found() = context.packageManager.queryIntentContentProviders(Intent("io.github.abnormisdictum.TOOLS").setPackage(context.packageName), 0).map { it.providerInfo.authority }
        assertEquals(emptyList<String>(), found())
        app.doorSwitches.set(DoorAbility.Read, true)
        assertEquals(listOf(authority), found())
    }

    @Test
    fun picturesTravelBesideTheMessage() {
        val answer = ask("tools/call", """"name":"picture","arguments":{"id":"m3"},""", DoorAbility.Read, DoorAbility.Pictures)
        assertTrue(answer.message, answer.files.isNotEmpty())
        answer.files.forEachIndexed { i, file ->
            assertTrue(answer.message, answer.message.contains(""""uri":"fd:$i""""))
            assertNotNull(ParcelFileDescriptor.AutoCloseInputStream(file).use { BitmapFactory.decodeStream(it) })
        }
        assertFalse("each file is named once, and no more", answer.message.contains("fd:${answer.files.size}"))
    }

    @Test
    fun launchersFromBeforeTheMessagesStillWork() {
        val old = OldCommands { command, values, id -> app.doorCommands.run(command, values, setOf(DoorAbility.Read), id) }
        fun answer(command: String, request: String) = runBlocking { old.answer(command, Bundle().apply { putString("request", request) }) }.getString("answer").orEmpty()
        assertTrue(answer("read", """{"id":"m1"}""").contains("Hi Pat"))
        assertTrue(answer("delete", """{"id":"m1"}""").contains(""""error":"off""""))
    }

    @Test
    fun theCallerIsKnownByItsNameAndItsKey() {
        // This app stands in for the launcher: its debug key is in the repository.
        val key = "64a4cd4942edde96c5072543e3ae0478fef57801297130c60e827f8f0b496f3d"
        val packages: PackageManager = context.packageManager
        val me = context.packageName
        assertTrue(CallerCheck(packages, me, key).accepts(me, Process.myUid()))
        assertFalse("another key", CallerCheck(packages, me).accepts(me, Process.myUid()))
        assertFalse("another name", CallerCheck(packages, "app.other", key).accepts(me, Process.myUid()))
        assertFalse("no name", CallerCheck(packages, me, key).accepts(null, Process.myUid()))
    }

    @Test
    fun eachCommandNeedsItsOwnSwitch() {
        val all = DoorAbility.entries.toSet()
        val needs = mapOf("search" to DoorAbility.Read, "read" to DoorAbility.Read, "picture" to DoorAbility.Pictures, "send" to DoorAbility.Send, "move" to DoorAbility.Move, "delete" to DoorAbility.Delete)
        for ((command, ability) in needs) assertEquals(command, DoorError.OFF, refusal(command, "{}", *(all - ability).toTypedArray()))
        assertEquals(DoorError.OFF, refusal("accounts", "{}"))
        assertTrue("nothing may reach the server", requests.isEmpty())
    }

    @Test
    fun mailIsFoundAndRead() {
        assertEquals("true", run("search", """{"words":"hello","unreadOnly":true,"limit":500}""", DoorAbility.Read).str("more"))
        assertTrue(requests.single().contains("q=hello&unread=1&limit=20"))
        assertEquals("Hi Pat", run("read", """{"id":"m1"}""", DoorAbility.Read).str("text"))
        assertTrue("reading must not mark as read", requests.none { it.startsWith("PATCH") })
    }

    @Test
    fun aMailWithABlankTextIsReadFromItsHtml() {
        assertEquals("Your order\n\nShips & arrives Monday", run("read", """{"id":"m2"}""", DoorAbility.Read).str("text"))
    }

    @Test
    fun aMailWithoutPlainTextIsDrawnFromTopToBottom() {
        assertEquals("true", run("read", """{"id":"m3"}""", DoorAbility.Read).str("htmlOnly"))
        val answer = runBlocking { app.doorCommands.run("picture", DoorRequest.parse("""{"id":"m3"}"""), setOf(DoorAbility.Read, DoorAbility.Pictures), requestId()) }
        val pictures = answer.pictures.map { file -> ParcelFileDescriptor.AutoCloseInputStream(file).use { BitmapFactory.decodeStream(it) } }
        val sizes = pictures.map { "${it.width}x${it.height}" }
        assertEquals(answer.words.toString(), pictures.size.toString(), answer.words.str("count"))
        assertEquals("false", answer.words.str("cut"))
        val density = context.resources.displayMetrics.density
        assertEquals("$sizes", 1800 * density, pictures.sumOf { it.height }.toFloat(), 20f)
        fun colour(p: Bitmap, y: Int) = p.getPixel(p.width / 2, y).let { if (Color.red(it) > 200 && Color.blue(it) < 60) "red" else if (Color.blue(it) > 200 && Color.red(it) < 60) "blue" else Integer.toHexString(it) }
        assertEquals("$sizes", "red", colour(pictures.first(), 10))
        assertEquals("$sizes", "blue", colour(pictures.last(), pictures.last().height - 10))
        assertTrue("no pictures from the internet", requests.none { it.contains("external") })
        assertTrue("nothing is left behind", context.cacheDir.listFiles().orEmpty().none { it.name.startsWith("mail") && it.name.endsWith(".jpg") })
    }

    @Test
    fun picturesFromTheInternetNeedTheirOwnSwitch() {
        runBlocking { app.doorCommands.run("picture", DoorRequest.parse("""{"id":"m3"}"""), setOf(DoorAbility.Read, DoorAbility.Pictures, DoorAbility.RemotePictures), requestId()) }
        assertTrue(requests.any { it.contains("/mail/messages/m3/html") && it.contains("external=1") })
    }

    @Test
    fun aMailIsSentOnceAndAsAgreed() {
        val mail = """{"account":"a1","to":["anna@x.test","bo@x.test"],"subject":"Re: Hello","text":"Yes","replyTo":"m1"}"""
        repeat(2) { assertTrue(ask("tools/call", """"name":"send","arguments":$mail,""", DoorAbility.Send).message.contains(""""state":"sent"""")) }
        val sent = requests.single { it.startsWith("POST /mail/send") }
        for (part in listOf(""""to":"anna@x.test, bo@x.test"""", """"body":"Yes"""", """"in_reply_to":"<1@x>"""", """"references":"<0@x> <1@x>"""")) assertTrue(sent, sent.contains(part))
    }

    @Test
    fun aLostConnectionIsNotCalledUnsent() {
        losesTheConnection = true
        assertEquals(DoorError.UNSURE, refusal("send", """{"account":"a1","to":["anna@x.test"],"text":"Yes"}""", DoorAbility.Send))
    }

    @Test
    fun mailIsMovedAndDeletedWhereAsked() {
        run("move", """{"id":"m1","folder":"b3"}""", DoorAbility.Move)
        assertTrue(requests.last().contains(""""mailbox_id":"b3""""))
        run("delete", """{"id":"m1"}""", DoorAbility.Delete)
        assertTrue(requests.last().startsWith("DELETE /mail/messages/m1?from=maildaemon"))
        run("delete", """{"id":"m1","alsoOnServer":true}""", DoorAbility.Delete)
        assertTrue(requests.last().startsWith("DELETE /mail/messages/m1?from=server"))
    }
}
