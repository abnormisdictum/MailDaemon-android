package io.github.abnormisdictum.maildaemon.door

import android.os.ParcelFileDescriptor
import kotlinx.serialization.json.JsonObject

/** What the launcher gets back: words as JSON, and the pictures of a mail as open files. */
class DoorAnswer(val words: JsonObject, val pictures: List<ParcelFileDescriptor> = emptyList()) : Reply
