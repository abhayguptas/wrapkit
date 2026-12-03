package dev.wrapkit.engines.pure.security

import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.InspectorSection
import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOptionSpec
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.log2
import kotlin.math.pow

/**
 * Offline password entropy & weakness analyzer (no network breach lists queried).
 */
class PasswordStrengthEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "password-strength",
        title = "Password Strength Audit",
        subtitle = "Measure keyspace entropy, pattern weaknesses, and offline crack resistance",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isSensitive = true,
        relatedToolIds = persistentListOf("password-generator", "passphrase-generator", "aes-text-cipher"),
        keywords = persistentListOf("password", "strength", "entropy", "audit", "crack", "security"),
        safetyNote = "Password stays strictly in local memory with FLAG_SECURE active and zero history logged.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val chars = raw.toCharArray()
        try {
            val hasLower = chars.any { it in 'a'..'z' }
            val hasUpper = chars.any { it in 'A'..'Z' }
            val hasDigit = chars.any { it in '0'..'9' }
            val hasSymbol = chars.any { !it.isLetterOrDigit() }
            var pool = 0
            if (hasLower) pool += 26
            if (hasUpper) pool += 26
            if (hasDigit) pool += 10
            if (hasSymbol) pool += 32

            val naiveBits = if (pool > 0) chars.size * log2(pool.toDouble()) else 0.0
            val uniqueChars = chars.toSet().size
            var penaltyBits = 0.0
            val warnings = mutableListOf<String>()

            if (uniqueChars <= chars.size / 2 && chars.size >= 4) {
                penaltyBits += 12.0
                warnings += "High character repetition ($uniqueChars unique of ${chars.size})"
            }
            val lowerStr = raw.lowercase(Locale.US)
            val commonFragments = listOf("password", "qwerty", "1234", "abcd", "admin", "letmein", "welcome")
            if (commonFragments.any { lowerStr.contains(it) }) {
                penaltyBits += 24.0
                warnings += "Contains predictable keyboard or dictionary sequence"
            }
            if (Regex("""(19|20)\d{2}""").containsMatchIn(lowerStr)) {
                penaltyBits += 8.0
                warnings += "Contains 4-digit year pattern"
            }

            val effectiveBits = (naiveBits - penaltyBits).coerceAtLeast(0.0)
            val rating = when {
                effectiveBits >= 80.0 -> "STRONG"
                effectiveBits >= 60.0 -> "GOOD"
                effectiveBits >= 40.0 -> "FAIR"
                else -> "WEAK"
            }
            val offlineGpuSeconds = 2.0.pow(effectiveBits.coerceAtMost(90.0)) / 1e10
            val onlineRateSeconds = 2.0.pow(effectiveBits.coerceAtMost(90.0)) / 100.0

            val entries = listOf(
                "Rating" to rating,
                "Length / Unique" to "${chars.size} chars ($uniqueChars unique)",
                "Character Pool Size" to "$pool symbols",
                "Effective Entropy" to String.format(Locale.US, "%.1f bits", effectiveBits),
                "Offline GPU (10^10/sec)" to formatDuration(offlineGpuSeconds),
                "Online Throttled (100/sec)" to formatDuration(onlineRateSeconds),
            )
            val riskEntries = if (warnings.isEmpty()) {
                listOf("Structural Findings" to "No common sequences or repetition penalties detected")
            } else {
                warnings.mapIndexed { idx, w -> "Finding ${idx + 1}" to w }
            }
            val summary = (entries + riskEntries).joinToString("\n") { "${it.first}: ${it.second}" }
            return ToolResult.Success(
                ToolOutput.StructuredInspectorResult(
                    title = "PASSWORD ENTROPY AUDIT",
                    sections = listOf(
                        InspectorSection("ENTROPY & CRACK ESTIMATES", entries),
                        InspectorSection("PATTERN CHECKS", riskEntries),
                    ),
                    rawSummaryText = summary,
                ),
            )
        } finally {
            chars.fill('\u0000')
        }
    }

    private fun formatDuration(seconds: Double): String = when {
        seconds < 1.0 -> "< 1 second"
        seconds < 60.0 -> "${seconds.toInt()} seconds"
        seconds < 3600.0 -> "${(seconds / 60).toInt()} minutes"
        seconds < 86400.0 -> "${(seconds / 3600).toInt()} hours"
        seconds < 31_536_000.0 -> "${(seconds / 86400).toInt()} days"
        seconds < 3.1536e10 -> "${(seconds / 31_536_000.0).toInt()} years"
        else -> "> 1,000 years"
    }
}

/**
 * Offline AES-256-GCM authenticated encryption & decryption using PBKDF2WithHmacSHA256.
 */
class AesTextCipherEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "aes-text-cipher",
        title = "AES-256-GCM Text Cipher",
        subtitle = "Encrypt or decrypt private notes locally with AES-256-GCM and PBKDF2-SHA256",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isSensitive = true,
        relatedToolIds = persistentListOf("password-generator", "hash-generator", "password-strength"),
        keywords = persistentListOf("aes", "encrypt", "decrypt", "gcm", "cipher", "vault", "note"),
        safetyNote = "Uses 210,000-iteration PBKDF2-HMAC-SHA256 + random 12-byte GCM IV + 128-bit auth tag. Key buffers are cleared after use.",
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Operation",
                defaultKey = "encrypt",
                choices = listOf(ChoiceItem("encrypt", "Encrypt"), ChoiceItem("decrypt", "Decrypt")),
            ),
            ToolOptionSpec.TextField(
                key = "passphrase",
                label = "Passphrase",
                defaultValue = "",
                placeholder = "Enter secret passphrase",
                isSensitive = true,
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val base = validateTextInput(input, policy)
        if (base is ValidationResult.Invalid) return base
        val passphrase = extractOptions(input)["passphrase"].orEmpty()
        if (passphrase.isEmpty()) {
            return ValidationResult.Invalid("Set a passphrase under Options → Passphrase first.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        context.checkCancelled()
        val opts = extractOptions(input)
        val mode = opts["mode"] ?: "encrypt"
        val passChars = opts["passphrase"].orEmpty().toCharArray()
        val keyBytes = ByteArray(32)

        try {
            val encoder = Base64.getEncoder()
            val decoder = Base64.getDecoder()
            val rng = SecureRandom()

            if (mode == "decrypt") {
                if (!raw.startsWith("WRAPKIT-GCM1:")) {
                    return ToolResult.Failure("Ciphertext must start with WRAPKIT-GCM1: envelope prefix.", "INVALID_FORMAT")
                }
                val segments = raw.removePrefix("WRAPKIT-GCM1:").split(":")
                if (segments.size != 3) {
                    return ToolResult.Failure("Malformed WRAPKIT-GCM1 payload.", "INVALID_FORMAT")
                }
                val salt = decoder.decode(segments[0])
                val iv = decoder.decode(segments[1])
                val cipherBytes = decoder.decode(segments[2])

                deriveKey(passChars, salt).copyInto(keyBytes)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                val plaintext = cipher.doFinal(cipherBytes)
                return ToolResult.Success(
                    ToolOutput.TextResult(
                        primaryText = plaintext.toString(StandardCharsets.UTF_8),
                        formatLabel = "DECRYPTED",
                        metrics = listOf(MetricItem("Auth Tag", "Verified")),
                    ),
                )
            } else {
                val salt = ByteArray(16).also(rng::nextBytes)
                val iv = ByteArray(12).also(rng::nextBytes)
                deriveKey(passChars, salt).copyInto(keyBytes)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                val ciphertext = cipher.doFinal(raw.toByteArray(StandardCharsets.UTF_8))
                val envelope = "WRAPKIT-GCM1:${encoder.encodeToString(salt)}:${encoder.encodeToString(iv)}:${encoder.encodeToString(ciphertext)}"
                return ToolResult.Success(
                    ToolOutput.TextResult(
                        primaryText = envelope,
                        formatLabel = "AES-256-GCM",
                        metrics = listOf(MetricItem("PBKDF2", "210k iters")),
                    ),
                )
            }
        } catch (e: Exception) {
            return ToolResult.Failure(
                userMessage = if (mode == "decrypt") "Decryption failed: wrong passphrase or corrupted ciphertext." else "Encryption failed: ${e.message}",
                diagnosticCode = "AES_CIPHER_ERROR",
            )
        } finally {
            passChars.fill('\u0000')
            keyBytes.fill(0)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, 210_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
