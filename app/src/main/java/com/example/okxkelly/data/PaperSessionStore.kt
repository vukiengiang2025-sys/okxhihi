package com.example.okxkelly.data

import com.example.okxkelly.domain.PaperSession
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Keeps the latest paper session on disk. The app and the background worker must share one instance. */
class PaperSessionStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _session = MutableStateFlow(read())
    val session: StateFlow<PaperSession?> = _session.asStateFlow()

    /** Replaces a finished session. Returns false when one is still running. */
    @Synchronized
    fun start(session: PaperSession): Boolean {
        if (_session.value?.isRunning == true) return false
        write(session)
        return true
    }

    /** Applies [transform] unless session [id] has ended or been replaced. Returns the states before and after. */
    @Synchronized
    fun update(id: Long, transform: (PaperSession) -> PaperSession): Pair<PaperSession, PaperSession>? {
        val before = _session.value?.takeIf { it.id == id && it.isRunning } ?: return null
        val after = transform(before)
        if (after != before) write(after)
        return before to after
    }

    private fun write(session: PaperSession) {
        // Replace the file in one step so a killed process cannot leave a half-written session.
        val temporary = File(file.path + ".tmp")
        temporary.writeText(json.encodeToString(PaperSession.serializer(), session))
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        _session.value = session
    }

    private fun read(): PaperSession? = try {
        if (file.exists()) json.decodeFromString(PaperSession.serializer(), file.readText()) else null
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }
}
