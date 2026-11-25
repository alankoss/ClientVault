package com.konstantin.clientvault.model

import org.json.JSONObject
import java.util.UUID

data class CompanyRecord(
    val id: String = UUID.randomUUID().toString(),
    val companyName: String,
    val domainNames: String,
    val domainControllers: String,
    val fortiGateway: String,
    val sslVpn: String = "",
    val vpnSettings: String = "",
    val preSharedKey: String = "",
    val adminUsername: String,
    val adminPassword: String,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun matchesQuery(rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        return companyName.lowercase().contains(q) ||
            domainNames.lowercase().contains(q) ||
            domainControllers.lowercase().contains(q) ||
            fortiGateway.lowercase().contains(q) ||
            sslVpn.lowercase().contains(q) ||
            vpnSettings.lowercase().contains(q) ||
            adminUsername.lowercase().contains(q) ||
            notes.lowercase().contains(q)
    }

    fun hasAnyVpnInfo(): Boolean {
        return fortiGateway.isNotBlank() ||
            sslVpn.isNotBlank() ||
            vpnSettings.isNotBlank() ||
            preSharedKey.isNotBlank()
    }

    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("companyName", companyName)
            put("domainNames", domainNames)
            put("domainControllers", domainControllers)
            put("fortiGateway", fortiGateway)
            put("sslVpn", sslVpn)
            put("vpnSettings", vpnSettings)
            put("preSharedKey", preSharedKey)
            put("adminUsername", adminUsername)
            put("adminPassword", adminPassword)
            put("notes", notes)
            put("updatedAt", updatedAt)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): CompanyRecord {
            return CompanyRecord(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                companyName = obj.optString("companyName", ""),
                domainNames = obj.optString("domainNames", ""),
                domainControllers = obj.optString("domainControllers", ""),
                fortiGateway = obj.optString("fortiGateway", ""),
                sslVpn = obj.optString("sslVpn", ""),
                vpnSettings = obj.optString("vpnSettings", ""),
                preSharedKey = obj.optString("preSharedKey", ""),
                adminUsername = obj.optString("adminUsername", ""),
                adminPassword = obj.optString("adminPassword", ""),
                notes = obj.optString("notes", ""),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}
