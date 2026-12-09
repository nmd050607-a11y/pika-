package com.example.whatsapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import com.example.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

object WhatsAppMessenger {

  private const val WHATSAPP_PACKAGE = "com.whatsapp"
  private const val AUTO_SEND_TIMEOUT_MS = 10_000L

  suspend fun sendMessage(
    context: Context,
    rawName: String,
    rawMessage: String,
    ensureContactsPermission: suspend () -> Boolean,
  ): String {
    val query = normalizeWhitespace(rawName)
    val message = rawMessage.trim()
    if (query.isEmpty()) {
      return "contact nahi mila: (naam khali hai)"
    }
    if (message.isEmpty()) {
      return "message khali hai, poora message batao"
    }

    val hasContactsPermission = ensureContactsPermission()
    if (!hasContactsPermission) {
      return "Contacts permission nahi mili, Contacts access allow karo"
    }

    val contacts = withContext(Dispatchers.IO) {
      loadDeduplicatedContacts(context)
    }
    if (contacts.isEmpty()) {
      return "contact nahi mila: $query"
    }

    val target = selectContact(query, contacts)
    when (target) {
      is ContactSelection.Selected -> Unit
      is ContactSelection.Multiple -> {
        return "Multiple contacts mile: ${target.names.joinToString(", ")}. User se poora naam poochho aur dobara tool chalao."
      }
      is ContactSelection.NotFound -> {
        val suggestions = target.suggestions.joinToString(", ")
        return if (suggestions.isNotEmpty()) {
          "contact nahi mila: $query — milte naam: $suggestions"
        } else {
          "contact nahi mila: $query"
        }
      }
    }

    val chosen = target.contact
    val last4 = chosen.normalizedPhone.takeLast(4)
    val recipientLabel = "${chosen.name} (****$last4)"

    val waUri = Uri.parse("https://wa.me/${chosen.normalizedPhone}?text=${Uri.encode(message)}")
    val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
      setPackage(WHATSAPP_PACKAGE)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    if (!JarvisAccessibilityService.isEnabled(context)) {
      return try {
        withContext(Dispatchers.Main) {
          context.startActivity(waIntent)
        }
        "$recipientLabel ke liye chat khol di. Accessibility band hai, Settings me on karo, abhi Send khud dabao"
      } catch (_: ActivityNotFoundException) {
        "WhatsApp phone me install nahi hai"
      } catch (e: Exception) {
        "whatsapp failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
      }
    }

    val sendDeferred = JarvisAccessibilityService.armPendingSend(AUTO_SEND_TIMEOUT_MS)
    return try {
      withContext(Dispatchers.Main) {
        context.startActivity(waIntent)
      }
      val sent = withTimeoutOrNull(AUTO_SEND_TIMEOUT_MS) {
        sendDeferred.await()
      } == true
      if (sent) {
        "$recipientLabel ko message bhej diya"
      } else {
        "$recipientLabel ke liye chat khol di par Send nahi daba, khud dabao"
      }
    } catch (_: ActivityNotFoundException) {
      "WhatsApp phone me install nahi hai"
    } catch (e: Exception) {
      "whatsapp failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    } finally {
      JarvisAccessibilityService.clearPendingSend(sent = false)
    }
  }

  private fun selectContact(query: String, contacts: List<ContactEntry>): ContactSelection {
    // 1. Exact full-name match (case-insensitive, collapsed spaces) bypasses similar names.
    val exactFullMatches = contacts.filter {
      normalizeWhitespace(it.name).equals(query, ignoreCase = true)
    }
    if (exactFullMatches.size == 1) {
      return ContactSelection.Selected(exactFullMatches.first())
    }
    if (exactFullMatches.size > 1) {
      val names = exactFullMatches
        .map { "${it.name} (****${it.normalizedPhone.takeLast(4)})" }
        .take(4)
      return ContactSelection.Multiple(names)
    }

    // 2. Otherwise rank by fuzzy score across distinct people.
    val scored = contacts
      .map { contact -> ScoredContact(contact, computeMatchScore(query, contact.name)) }
      .sortedByDescending { it.score }

    val top1 = scored.first()
    if (top1.score < 0.60) {
      return ContactSelection.NotFound(scored.take(3).map { it.contact.name })
    }

    val closeThreshold = (top1.score - 0.06).coerceAtLeast(0.62)
    val closeMatches = scored.filter { it.score >= closeThreshold }
    val distinctPeople = closeMatches
      .distinctBy { "${normalizeWhitespace(it.contact.name).lowercase(Locale.ROOT)}|${it.contact.last10}" }

    if (distinctPeople.size >= 2) {
      val names = distinctPeople.map { it.contact.name }.distinct().take(4)
      if (names.size >= 2) {
        return ContactSelection.Multiple(names)
      }
    }

    return ContactSelection.Selected(top1.contact)
  }

  private fun loadDeduplicatedContacts(context: Context): List<ContactEntry> {
    val projection = arrayOf(
      ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
      ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
      ContactsContract.CommonDataKinds.Phone.NUMBER,
      ContactsContract.CommonDataKinds.Phone.TYPE,
      ContactsContract.RawContacts.ACCOUNT_TYPE,
    )
    val cursor = try {
      context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        projection,
        null,
        null,
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
      )
    } catch (_: SecurityException) {
      null
    } ?: return emptyList()

    val rawRows = mutableListOf<RawPhoneRow>()
    cursor.use { c ->
      val idCol = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
      val nameCol = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
      val numCol = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
      val typeCol = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
      val acctCol = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
      if (idCol < 0 || nameCol < 0 || numCol < 0) return emptyList()

      while (c.moveToNext()) {
        val contactId = c.getLong(idCol)
        val name = normalizeWhitespace(c.getString(nameCol).orEmpty())
        val rawNumber = c.getString(numCol)?.trim().orEmpty()
        if (name.isEmpty() || rawNumber.isEmpty()) continue

        val digitsOnly = rawNumber.filter { it.isDigit() }
        val last10 = if (digitsOnly.length > 10) digitsOnly.takeLast(10) else digitsOnly
        if (last10.length < 7) continue

        val normalizedPhone = normalizePhoneNumber(rawNumber)
        if (normalizedPhone.length < 7) continue

        val phoneType = if (typeCol >= 0) c.getInt(typeCol) else -1
        val accountType = if (acctCol >= 0) c.getString(acctCol).orEmpty() else ""

        rawRows.add(
          RawPhoneRow(
            contactId = contactId,
            name = name,
            last10 = last10,
            normalizedPhone = normalizedPhone,
            hasExplicitCountryCode = rawNumber.trim().startsWith("+") || rawNumber.trim().startsWith("00"),
            isWhatsAppAccount = accountType.equals(WHATSAPP_PACKAGE, ignoreCase = true),
            isMobile = phoneType == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
          ),
        )
      }
    }

    if (rawRows.isEmpty()) return emptyList()

    // Step 1: Any rows sharing the exact same last 10 digits represent the SAME contact/number.
    val byLast10: List<RawPhoneRow> = rawRows
      .groupBy { it.last10 }
      .values
      .map { group ->
        val bestRow = group.sortedWith(
          compareByDescending<RawPhoneRow> { it.isWhatsAppAccount }
            .thenByDescending { it.hasExplicitCountryCode }
            .thenByDescending { it.isMobile },
        ).first()
        // Prefer a readable non-WhatsApp display name if one is longer/cleaner, otherwise bestRow.name.
        val bestName = group
          .sortedWith(
            compareByDescending<RawPhoneRow> { !it.isWhatsAppAccount }
              .thenByDescending { it.name.length },
          )
          .first()
          .name
        bestRow.copy(name = bestName)
      }

    // Step 2: If a single contactId still has multiple different numbers, prefer com.whatsapp then MOBILE.
    val byContactId = byLast10
      .groupBy { it.contactId }
      .values
      .map { numbersForContact ->
        val preferred = numbersForContact.sortedWith(
          compareByDescending<RawPhoneRow> { it.isWhatsAppAccount }
            .thenByDescending { it.isMobile }
            .thenByDescending { it.hasExplicitCountryCode },
        ).first()
        ContactEntry(
          contactId = preferred.contactId,
          name = preferred.name,
          last10 = preferred.last10,
          normalizedPhone = preferred.normalizedPhone,
        )
      }

    return byContactId
  }

  private fun normalizePhoneNumber(raw: String): String {
    val trimmed = raw.trim()
    val hasPlus = trimmed.startsWith("+")
    val startsWithDoubleZero = trimmed.startsWith("00")
    val digitsOnly = trimmed.filter { it.isDigit() }
    if (digitsOnly.isEmpty()) return ""

    return when {
      hasPlus -> digitsOnly
      startsWithDoubleZero && digitsOnly.length > 2 -> digitsOnly.substring(2)
      digitsOnly.length == 11 && digitsOnly.startsWith("0") -> "91${digitsOnly.substring(1)}"
      digitsOnly.length in 7..10 -> "91$digitsOnly"
      else -> digitsOnly
    }
  }

  private fun normalizeWhitespace(value: String): String {
    return value.trim().replace(Regex("\\s+"), " ")
  }

  private fun computeMatchScore(query: String, candidate: String): Double {
    val queryNorm = query.lowercase(Locale.ROOT).trim()
    val labelNorm = candidate.lowercase(Locale.ROOT).trim()
    if (queryNorm == labelNorm) return 1.0

    val nonLetterDigit = Regex("[^\\p{L}\\p{Nd}]")
    val queryCompact = queryNorm.replace(nonLetterDigit, "")
    val labelCompact = labelNorm.replace(nonLetterDigit, "")
    if (queryCompact.isEmpty() || labelCompact.isEmpty()) return 0.0
    if (queryCompact == labelCompact) return 0.99

    val minLen = minOf(queryCompact.length, labelCompact.length).toDouble()
    val maxLen = maxOf(queryCompact.length, labelCompact.length).toDouble()

    if (labelCompact.startsWith(queryCompact) ||
      (queryCompact.length >= 3 && queryCompact.startsWith(labelCompact))
    ) {
      return 0.90 + 0.06 * (minLen / maxLen)
    }

    val labelWords = labelNorm
      .split(Regex("[^\\p{L}\\p{Nd}]+"))
      .filter { it.isNotEmpty() }

    if (labelWords.any { it == queryCompact }) return 0.95

    if (queryCompact.length >= 3 && labelCompact.contains(queryCompact)) {
      return 0.84 + 0.06 * (minLen / maxLen)
    }

    val fullDist = levenshteinDistance(queryCompact, labelCompact)
    val fullSim = 1.0 - (fullDist.toDouble() / maxLen)

    val bestWordSim = labelWords.maxOfOrNull { word ->
      val wordMax = maxOf(queryCompact.length, word.length).coerceAtLeast(1)
      val dist = levenshteinDistance(queryCompact, word)
      1.0 - (dist.toDouble() / wordMax)
    } ?: 0.0

    return maxOf(fullSim, bestWordSim * 0.95)
  }

  private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)

    for (i in a.indices) {
      curr[0] = i + 1
      for (j in b.indices) {
        val cost = if (a[i] == b[j]) 0 else 1
        curr[j + 1] = minOf(
          curr[j] + 1,
          prev[j + 1] + 1,
          prev[j] + cost,
        )
      }
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[b.length]
  }

  private sealed interface ContactSelection {
    data class Selected(val contact: ContactEntry) : ContactSelection
    data class Multiple(val names: List<String>) : ContactSelection
    data class NotFound(val suggestions: List<String>) : ContactSelection
  }

  private data class RawPhoneRow(
    val contactId: Long,
    val name: String,
    val last10: String,
    val normalizedPhone: String,
    val hasExplicitCountryCode: Boolean,
    val isWhatsAppAccount: Boolean,
    val isMobile: Boolean,
  )

  private data class ContactEntry(
    val contactId: Long,
    val name: String,
    val last10: String,
    val normalizedPhone: String,
  )

  private data class ScoredContact(
    val contact: ContactEntry,
    val score: Double,
  )
}
