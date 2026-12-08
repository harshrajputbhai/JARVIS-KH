package com.jarvis.kh.core

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AppGuardEntry(
    val packageName: String,
    val appName: String,
    val isSensitiveFinancialOrOtp: Boolean,
    val accessGranted: Boolean
)

data class PendingGatekeeperRequest(
    val id: String,
    val targetAppOrAction: String,
    val reason: String,
    val hasSystemPermission: Boolean,
    val requiresOtpOrPayment: Boolean
)

class SecurityVaultEngine(private val context: Context) {
    private val alias = "JARVIS_KH_MASTER_AES256"
    private val vaultFile = File(context.filesDir, "kh_vault.enc")
    private val auditFile = File(context.filesDir, "kh_audit.chain")
    private val prefs = context.getSharedPreferences("jarvis_kh_guard", Context.MODE_PRIVATE)

    private val _installedApps = MutableStateFlow<List<AppGuardEntry>>(emptyList())
    val installedApps: StateFlow<List<AppGuardEntry>> = _installedApps

    private val _pendingApproval = MutableStateFlow<PendingGatekeeperRequest?>(null)
    val pendingApproval: StateFlow<PendingGatekeeperRequest?> = _pendingApproval

    private val _auditLogs = MutableStateFlow<List<String>>(emptyList())
    val auditLogs: StateFlow<List<String>> = _auditLogs

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.getKey(alias, null)?.let { return it as SecretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    suspend fun saveSecret(key: String, value: String) = withContext(Dispatchers.IO) {
        val current = loadAllSecrets().toMutableMap()
        current[key] = value
        val json = JSONObject(current as Map<*, *>).toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val enc = cipher.doFinal(json)
        val payload = Base64.encodeToString(iv + enc, Base64.NO_WRAP)
        vaultFile.writeText(payload)
        appendAudit("VAULT_WRITE: Key '$key' sealed with AES-256-GCM")
    }

    suspend fun loadAllSecrets(): Map<String, String> = withContext(Dispatchers.IO) {
        if (!vaultFile.exists()) return@withContext emptyMap()
        try {
            val raw = Base64.decode(vaultFile.readText(), Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, 12)
            val enc = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val obj = JSONObject(String(cipher.doFinal(enc), Charsets.UTF_8))
            obj.keys().asSequence().associateWith { obj.getString(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun scanInstalledApps() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { info ->
                val label = pm.getApplicationLabel(info).toString()
                val pkg = info.packageName
                val low = "$pkg $label".lowercase()
                val sensitive = listOf(
                    "upi", "bank", "pay", "fampay", "famapp", "gpay", "phonepe",
                    "paytm", "sms", "messaging", "otp", "auth", "wallet", "bhim"
                ).any { low.contains(it) }
                val allowed = prefs.getBoolean("app_allow_$pkg", false)
                AppGuardEntry(pkg, label, sensitive, allowed)
            }
            .sortedWith(compareByDescending<AppGuardEntry> { it.isSensitiveFinancialOrOtp }.thenBy { it.appName })
        _installedApps.value = apps
    }

    fun setAppAccess(packageName: String, allowed: Boolean) {
        prefs.edit().putBoolean("app_allow_$packageName", allowed).apply()
        _installedApps.value = _installedApps.value.map {
            if (it.packageName == packageName) it.copy(accessGranted = allowed) else it
        }
        appendAudit("APP_ACCESS: $packageName -> ${if (allowed) "GRANTED" else "REVOKED"}")
    }

    fun requestAppOrOtpAction(
        targetAppOrAction: String,
        reason: String,
        hasSystemPermission: Boolean,
        requiresOtpOrPayment: Boolean
    ): String {
        val id = "REQ-${System.currentTimeMillis() % 100000}"
        _pendingApproval.value = PendingGatekeeperRequest(
            id = id,
            targetAppOrAction = targetAppOrAction,
            reason = reason,
            hasSystemPermission = hasSystemPermission,
            requiresOtpOrPayment = requiresOtpOrPayment
        )
        val permText = if (hasSystemPermission) "permissions HAI" else "permissions NHI HAI"
        appendAudit("FIREWALL_HOLD [$id]: $targetAppOrAction ($permText)")
        return "Sir, '$targetAppOrAction' ke liye action/OTP lena zaroori hai ($reason). Mere paas $permText. Kya main OTP/access lu ya block karu? Screen par Approve ya Deny karein."
    }

    fun resolveGatekeeper(approved: Boolean): String {
        val req = _pendingApproval.value ?: return "Koi pending firewall request nahi hai."
        _pendingApproval.value = null
        return if (approved) {
            appendAudit("FIREWALL_APPROVED [${req.id}]: ${req.targetAppOrAction}")
            "Approved, Sir. '${req.targetAppOrAction}' ke liye access execute kar raha hoon."
        } else {
            appendAudit("FIREWALL_BLOCKED [${req.id}]: ${req.targetAppOrAction}")
            "Blocked, Sir. '${req.targetAppOrAction}' aur OTP access rok diya gaya hai."
        }
    }

    fun appendAudit(event: String) {
        try {
            val prevHash = if (auditFile.exists()) {
                auditFile.readLines().lastOrNull()?.substringBefore("|") ?: "GENESIS"
            } else "GENESIS"
            val entry = "${System.currentTimeMillis()}|$prevHash|$event"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(entry.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(16)
            val line = "$digest | $event"
            auditFile.appendText("$line\n")
            _auditLogs.value = (listOf(line) + _auditLogs.value).take(40)
        } catch (_: Exception) {}
    }

    fun redactSecrets(text: String): String {
        return text
            .replace(Regex("AIza[0-9A-Za-z-_]{20,}"), "AIza***REDACTED***")
            .replace(Regex("gsk_[0-9A-Za-z]{20,}"), "gsk_***REDACTED***")
            .replace(Regex("\\b\\d{4,6}\\b(?=.*otp)", RegexOption.IGNORE_CASE), "****")
    }
}
