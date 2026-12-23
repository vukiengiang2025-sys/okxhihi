package com.example.okxkelly.data

import com.example.okxkelly.domain.PaperSession
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/** Keeps running and past sessions on disk, newest first. The app and the background worker must share one instance. */
class PaperSessionStore(file: File) {
    private val storage = JsonFile(file, ListSerializer(PaperSession.serializer()))
    private val _sessions = MutableStateFlow(storage.read().orEmpty())
    val sessions: StateFlow<List<PaperSession>> = _sessions.asStateFlow()

    /** Returns false when [MAX_RUNNING] sessions are already running. */
    @Synchronized
    fun start(session: PaperSession): Boolean {
        val current = _sessions.value
        if (current.count { it.isRunning } >= MAX_RUNNING || current.any { it.id == session.id }) return false
        val ended = current.filterNot { it.isRunning }.take(MAX_ENDED).toSet()
        write(listOf(session) + current.filter { it.isRunning || it in ended })
        return true
    }

    /** Adds sessions from a backup, skipping known ones and those beyond the limits. Returns how many were added. */
    @Synchronized
    fun restore(sessions: List<PaperSession>): Int {
        val current = _sessions.value
        val added = sessions.distinctBy { it.id }.filter { new -> current.none { it.id == new.id } }
        val (running, ended) = (current + added).partition { it.isRunning }
        val kept = (running.take(MAX_RUNNING) + ended.sortedByDescending { it.id }.take(MAX_ENDED)).sortedByDescending { it.id }
        if (kept != current) write(kept)
        return added.count { it in kept }
    }

    /** Applies [transform] unless session [id] has ended or been removed. Returns the states before and after. */
    @Synchronized
    fun update(id: Long, transform: (PaperSession) -> PaperSession): Pair<PaperSession, PaperSession>? {
        val before = _sessions.value.firstOrNull { it.id == id && it.isRunning } ?: return null
        val after = transform(before)
        if (after != before) write(_sessions.value.map { if (it.id == id) after else it })
        return before to after
    }

    /** Unlike [update], this also works on ended sessions, because a note changes no result. */
    @Synchronized
    fun annotate(id: Long, note: String) {
        val annotated = _sessions.value.map { if (it.id == id) it.copy(note = note) else it }
        if (annotated != _sessions.value) write(annotated)
    }

    /** Removes an ended session. Running sessions must be stopped first. */
    @Synchronized
    fun delete(id: Long) {
        val remaining = _sessions.value.filterNot { it.id == id && !it.isRunning }
        if (remaining.size != _sessions.value.size) write(remaining)
    }

    private fun write(sessions: List<PaperSession>) {
        storage.write(sessions)
        _sessions.value = sessions
    }

    companion object {
        const val MAX_RUNNING = 10
        const val MAX_ENDED = 50
    }
}
