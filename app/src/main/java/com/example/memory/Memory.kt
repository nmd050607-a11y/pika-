package com.example.memory

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MemoryEntry(
  val text: String,
  val time: String,
)

class Memory(context: Context) {

  private val appContext = context.applicationContext
  private val memoryFile = File(appContext.filesDir, FILE_NAME)
  private val tempFile = File(appContext.filesDir, TEMP_FILE_NAME)

  fun all(): List<MemoryEntry> = synchronized(LOCK) {
    readEntriesLocked()
  }

  fun add(rawText: String): MemoryEntry? = synchronized(LOCK) {
    val cleanText = rawText.trim().replace(Regex("\\s+"), " ")
    if (cleanText.isEmpty()) return@synchronized null

    val entries = readEntriesLocked().toMutableList()
    // Avoid exact duplicate facts while refreshing timestamp if repeated.
    entries.removeAll { it.text.equals(cleanText, ignoreCase = true) }

    val nowFormatted = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH).format(Date())
    val added = MemoryEntry(text = cleanText, time = nowFormatted)
    entries.add(added)

    while (entries.size > MAX_ENTRIES) {
      entries.removeAt(0)
    }

    writeEntriesAtomicallyLocked(entries)
    added
  }

  fun remove(rawAbout: String): List<MemoryEntry> = synchronized(LOCK) {
    val query = rawAbout.trim().replace(Regex("\\s+"), " ")
    if (query.isEmpty()) return@synchronized emptyList()

    val entries = readEntriesLocked()
    if (entries.isEmpty()) return@synchronized emptyList()

    val queryLower = query.lowercase(Locale.ROOT)
    val removed = entries.filter { entry ->
      entry.text.lowercase(Locale.ROOT).contains(queryLower)
    }.ifEmpty {
      val keywords = queryLower
        .split(Regex("[^\\p{L}\\p{Nd}]+"))
        .filter { it.length >= 3 }
      if (keywords.isEmpty()) {
        emptyList()
      } else {
        entries.filter { entry ->
          val textLower = entry.text.lowercase(Locale.ROOT)
          keywords.all { kw -> textLower.contains(kw) }
        }
      }
    }

    if (removed.isEmpty()) return@synchronized emptyList()

    val remaining = entries.filterNot { it in removed }
    writeEntriesAtomicallyLocked(remaining)
    removed
  }

  fun removeEntry(entry: MemoryEntry): Boolean = synchronized(LOCK) {
    val entries = readEntriesLocked()
    val updated = entries.filterNot {
      it.text == entry.text && it.time == entry.time
    }
    if (updated.size == entries.size) return@synchronized false
    writeEntriesAtomicallyLocked(updated)
    true
  }

  private fun readEntriesLocked(): List<MemoryEntry> {
    if (!memoryFile.exists()) return emptyList()
    return try {
      val raw = memoryFile.readText(Charsets.UTF_8).trim()
      if (raw.isEmpty()) return emptyList()
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val text = obj.optString("text").trim()
          val time = obj.optString("time").trim()
          if (text.isNotEmpty()) {
            add(MemoryEntry(text = text, time = time))
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun writeEntriesAtomicallyLocked(entries: List<MemoryEntry>) {
    val array = JSONArray()
    entries.forEach { entry ->
      array.put(
        JSONObject().apply {
          put("text", entry.text)
          put("time", entry.time)
        },
      )
    }
    val jsonBytes = array.toString(2).toByteArray(Charsets.UTF_8)

    memoryFile.parentFile?.mkdirs()
    FileOutputStream(tempFile).use { fos ->
      fos.write(jsonBytes)
      fos.fd.sync()
    }
    if (!tempFile.renameTo(memoryFile)) {
      tempFile.copyTo(memoryFile, overwrite = true)
      tempFile.delete()
    }
  }

  companion object {
    private const val FILE_NAME = "memory.json"
    private const val TEMP_FILE_NAME = "memory.json.tmp"
    private const val MAX_ENTRIES = 50
    private val LOCK = Any()
  }
}
