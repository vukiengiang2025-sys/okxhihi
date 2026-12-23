package com.example.okxkelly.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** One value stored as JSON. Writes replace the file in one step, so a killed process cannot leave half a file. */
class JsonFile<T : Any>(private val file: File, private val serializer: KSerializer<T>) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Null when nothing usable is stored. An unreadable file is set aside instead of being overwritten later. */
    fun read(): T? = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else null
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        setAside()
    } catch (_: IllegalArgumentException) {
        setAside()
    }

    @Throws(IOException::class)
    fun write(value: T) {
        val temporary = File(file.path + ".tmp")
        temporary.writeText(json.encodeToString(serializer, value))
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun setAside(): T? {
        file.renameTo(File(file.path + ".bad"))
        return null
    }
}
