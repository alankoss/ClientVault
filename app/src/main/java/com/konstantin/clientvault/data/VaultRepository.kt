package com.konstantin.clientvault.data

import android.content.Context
import com.konstantin.clientvault.model.CompanyRecord
import com.konstantin.clientvault.security.CryptoManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class VaultRepository(context: Context) {
    private val appContext = context.applicationContext
    private val vaultFile = File(appContext.filesDir, "vault_records_v1.enc")
    private val prefs = appContext.getSharedPreferences("client_vault_prefs", Context.MODE_PRIVATE)

    fun loadRecords(): List<CompanyRecord> {
        if (!vaultFile.exists()) return emptyList()
        val encrypted = vaultFile.readBytes()
        if (encrypted.isEmpty()) return emptyList()
        val plainJson = String(CryptoManager.decryptLocal(encrypted), Charsets.UTF_8)
        return parseRecordsJson(plainJson)
    }

    fun saveRecords(records: List<CompanyRecord>) {
        val sorted = records.sortedBy { it.companyName.lowercase() }
        val json = serializeRecordsJson(sorted)
        val encrypted = CryptoManager.encryptLocal(json.toByteArray(Charsets.UTF_8))
        val tempFile = File(appContext.filesDir, "vault_records_v1.tmp")
        tempFile.writeBytes(encrypted)
        if (!tempFile.renameTo(vaultFile)) {
            vaultFile.writeBytes(encrypted)
            tempFile.delete()
        }
    }

    fun createEncryptedBackupContent(records: List<CompanyRecord>, backupPassword: String): String {
        val payload = serializeRecordsJson(records)
        return CryptoManager.encryptBackup(payload, backupPassword)
    }

    fun restoreEncryptedBackupContent(
        envelopeJson: String,
        backupPassword: String,
        mergeWithExisting: Boolean,
        existingRecords: List<CompanyRecord>
    ): List<CompanyRecord> {
        val decryptedJson = CryptoManager.decryptBackup(envelopeJson, backupPassword)
        val imported = parseRecordsJson(decryptedJson)

        val finalRecords = if (mergeWithExisting) {
            val mapById = existingRecords.associateBy { it.id }.toMutableMap()
            for (item in imported) {
                val existing = mapById[item.id]
                if (existing == null || item.updatedAt >= existing.updatedAt) {
                    mapById[item.id] = item
                }
            }
            mapById.values.toList()
        } else {
            imported
        }

        saveRecords(finalRecords)
        return finalRecords.sortedBy { it.companyName.lowercase() }
    }

    fun getLanguage(): String = prefs.getString("lang", "RU") ?: "RU"

    fun setLanguage(lang: String) {
        prefs.edit().putString("lang", lang).apply()
    }

    fun getLastBackupTimestamp(): Long = prefs.getLong("last_backup_ts", 0L)

    fun recordBackupTimestamp() {
        prefs.edit().putLong("last_backup_ts", System.currentTimeMillis()).apply()
    }

    private fun serializeRecordsJson(records: List<CompanyRecord>): String {
        val arr = JSONArray()
        records.forEach { arr.put(it.toJson()) }
        return JSONObject().apply {
            put("schema", 1)
            put("records", arr)
        }.toString()
    }

    private fun parseRecordsJson(jsonStr: String): List<CompanyRecord> {
        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray("records") ?: JSONArray()
        val list = ArrayList<CompanyRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(CompanyRecord.fromJson(obj))
        }
        return list.sortedBy { it.companyName.lowercase() }
    }
}
