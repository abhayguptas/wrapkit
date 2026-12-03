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
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/** Offline RFC 6238 TOTP / otpauth:// code step inspector & secret verifier with FLAG_SECURE enabled. */
class Totp2faInspectorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "totp-2fa-inspector",
        title = "Offline 2FA TOTP Tester",
        subtitle = "Test Base32 TOTP or otpauth:// secrets strictly offline (FLAG_SECURE active)",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Keys & Auth",
        isSensitive = true,
        keywords = persistentListOf("totp", "2fa", "otpauth", "authenticator", "hmac", "mfa"),
        safetyNote = "FLAG_SECURE is enabled and secrets stay strictly in temporary memory without persistence.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim()
        var secretB32 = raw
        var algo = "SHA1"
        var digits = 6
        var period = 30L
        var issuerLabel = "Manual Base32 Secret"

        if (raw.startsWith("otpauth://", ignoreCase = true)) {
            val query = raw.substringAfter('?', "")
            val params = query.split('&').associate {
                it.substringBefore('=').lowercase(Locale.US) to
                    URLDecoder.decode(it.substringAfter('=', ""), Charsets.UTF_8.name())
            }
            secretB32 = params["secret"] ?: return ToolResult.Failure("Missing secret= inside otpauth:// URI.", "TOTP_NO_SECRET")
            algo = (params["algorithm"] ?: "SHA1").uppercase(Locale.US)
            digits = (params["digits"]?.toIntOrNull() ?: 6).coerceIn(6, 8)
            period = (params["period"]?.toLongOrNull() ?: 30L).coerceAtLeast(10L)
            issuerLabel = URLDecoder.decode(raw.substringAfter("://totp/", "").substringBefore('?'), Charsets.UTF_8.name())
                .ifEmpty { params["issuer"] ?: "otpauth URI" }
        }

        val keyBytes = decodeBase32(secretB32)
            ?: return ToolResult.Failure("Invalid Base32 secret (expected A-Z, 2-7 characters).", "TOTP_BASE32_ERROR")
        if (keyBytes.isEmpty()) return ToolResult.Failure("Secret key is empty.", "TOTP_EMPTY")

        val nowSec = System.currentTimeMillis() / 1000L
        val step = nowSec / period
        val remaining = period - (nowSec % period)
        val hmacAlgo = when (algo) {
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }

        val prevCode = computeTotp(keyBytes, step - 1, digits, hmacAlgo)
        val curCode = computeTotp(keyBytes, step, digits, hmacAlgo)
        val nextCode = computeTotp(keyBytes, step + 1, digits, hmacAlgo)
        keyBytes.fill(0)

        val entries = listOf(
            "Label" to issuerLabel,
            "Current Code" to "$curCode (${remaining}s left)",
            "Previous Window" to prevCode,
            "Next Window" to nextCode,
            "Parameters" to "$digits digits · ${period}s step · $algo",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "OFFLINE RFC 6238 TOTP",
                sections = listOf(InspectorSection("VERIFICATION CODES", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun computeTotp(key: ByteArray, counter: Long, digits: Int, macAlgo: String): String {
        val msg = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(macAlgo)
        mac.init(SecretKeySpec(key, macAlgo))
        val hash = mac.doFinal(msg)
        val offset = hash.last().toInt() and 0x0F
        val bin = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val mod = 10.0.pow(digits.toDouble()).toInt()
        return String.format(Locale.US, "%0${digits}d", bin % mod)
    }

    private fun decodeBase32(input: String): ByteArray? {
        val cleaned = input.uppercase(Locale.US).replace(Regex("[\\s=\\-]+"), "")
        if (cleaned.isEmpty()) return ByteArray(0)
        val out = ArrayList<Byte>(cleaned.length * 5 / 8)
        var buffer = 0
        var bitsLeft = 0
        for (ch in cleaned) {
            val val5 = BASE32_ALPHABET.indexOf(ch)
            if (val5 < 0) return null
            buffer = (buffer shl 5) or val5
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer ushr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private companion object {
        const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    }
}

/** Splits secrets using GF(256) Shamir Secret Sharing (K-of-N) or reconstructs from K hex shares. */
class ShamirSecretShareEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "shamir-secret-share",
        title = "Shamir Secret Splitter (M-of-N)",
        subtitle = "Split recovery passphrases across N shares needing K to reconstruct over GF(256)",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Keys & Auth",
        isSensitive = true,
        keywords = persistentListOf("shamir", "secret", "split", "threshold", "backup", "sss", "recovery"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Operation",
                defaultKey = "split",
                choices = listOf(
                    ChoiceItem("split", "Split Secret → N Shares"),
                    ChoiceItem("combine", "Combine Share Lines → Secret"),
                ),
            ),
            ToolOptionSpec.IntSlider("threshold_k", "Threshold K Required", 2, 10, defaultValue = 3),
            ToolOptionSpec.IntSlider("total_n", "Total Shares N", 2, 12, defaultValue = 5),
        ),
        safetyNote = "Operates locally over GF(256) with AES-modulus (0x11B) polynomials and FLAG_SECURE window protection.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val mode = opts["mode"] ?: "split"
        if (mode == "combine") {
            return combineShares(raw.lines().map { it.trim() }.filter { it.isNotEmpty() })
        }
        val secretBytes = raw.encodeToByteArray()
        if (secretBytes.isEmpty()) return ToolResult.Failure("Enter secret text to split.", "SSS_EMPTY")
        if (secretBytes.size > 4_096) return ToolResult.Failure("Keep secret under 4,096 bytes.", "SSS_TOO_LARGE")
        val k = (opts["threshold_k"]?.toIntOrNull() ?: 3).coerceIn(2, 10)
        val n = (opts["total_n"]?.toIntOrNull() ?: 5).coerceIn(k, 12)

        val rng = SecureRandom()
        val shares = Array(n) { ByteArray(secretBytes.size) }
        val coeffs = ByteArray(k)
        for (byteIdx in secretBytes.indices) {
            context.checkCancelled()
            coeffs[0] = secretBytes[byteIdx]
            for (c in 1 until k) {
                coeffs[c] = (rng.nextInt(255) + 1).toByte()
            }
            for (xIdx in 1..n) {
                shares[xIdx - 1][byteIdx] = evalPoly(coeffs, xIdx)
            }
        }
        coeffs.fill(0)
        secretBytes.fill(0)
        val shareLines = shares.mapIndexed { idx, bytes ->
            val hex = bytes.joinToString("") { String.format(Locale.US, "%02x", it) }
            bytes.fill(0)
            "wkit-sss:$k:${idx + 1}:$hex"
        }
        return successText(
            text = shareLines.joinToString("\n"),
            format = "SHARES ($k-of-$n)",
            metrics = listOf(MetricItem("Threshold K", "$k"), MetricItem("Total N", "$n")),
        )
    }

    private fun combineShares(lines: List<String>): ToolResult<ToolOutput.TextResult> {
        val parsed = lines.mapNotNull { line ->
            val parts = line.split(':')
            if (parts.size != 4 || parts[0] != "wkit-sss") return@mapNotNull null
            val kReq = parts[1].toIntOrNull() ?: return@mapNotNull null
            val x = parts[2].toIntOrNull() ?: return@mapNotNull null
            val hex = parts[3]
            if (hex.length % 2 != 0 || hex.isEmpty()) return@mapNotNull null
            val bytes = ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            Triple(kReq, x, bytes)
        }
        if (parsed.size < 2) {
            return ToolResult.Failure("Paste at least K valid 'wkit-sss:K:X:hex' share lines.", "SSS_PARSE_ERROR")
        }
        val kNeeded = parsed.first().first
        if (parsed.size < kNeeded) {
            return ToolResult.Failure("Provided ${parsed.size} share(s), but threshold requires at least $kNeeded.", "SSS_THRESHOLD_SHORT")
        }
        val len = parsed.first().third.size
        if (parsed.any { it.third.size != len }) {
            return ToolResult.Failure("Shares have mismatched lengths.", "SSS_LEN_MISMATCH")
        }
        val useShares = parsed.distinctBy { it.second }.take(kNeeded)
        if (useShares.size < kNeeded) {
            return ToolResult.Failure("Duplicate share indices found; need $kNeeded distinct shares.", "SSS_DUPLICATE_INDEX")
        }
        val recovered = ByteArray(len)
        for (byteIdx in 0 until len) {
            var acc = 0
            for (i in useShares.indices) {
                val xi = useShares[i].second
                val yi = useShares[i].third[byteIdx].toInt() and 0xFF
                var num = 1
                var den = 1
                for (j in useShares.indices) {
                    if (i != j) {
                        val xj = useShares[j].second
                        num = gfMul(num, xj)
                        den = gfMul(den, xi xor xj)
                    }
                }
                acc = acc xor gfMul(yi, gfMul(num, gfInv(den)))
            }
            recovered[byteIdx] = acc.toByte()
        }
        val out = recovered.decodeToString()
        recovered.fill(0)
        return successText(out, format = "RECOVERED", metrics = listOf(MetricItem("Used Shares", "$kNeeded")))
    }

    private fun evalPoly(coeffs: ByteArray, x: Int): Byte {
        var acc = 0
        for (idx in coeffs.indices.reversed()) {
            acc = gfMul(acc, x) xor (coeffs[idx].toInt() and 0xFF)
        }
        return acc.toByte()
    }

    private fun gfMul(aIn: Int, bIn: Int): Int {
        var a = aIn
        var b = bIn
        var p = 0
        repeat(8) {
            if ((b and 1) != 0) p = p xor a
            val hi = a and 0x80
            a = (a shl 1) and 0xFF
            if (hi != 0) a = a xor 0x1B
            b = b ushr 1
        }
        return p
    }

    private fun gfInv(a: Int): Int {
        var res = 1
        var base = a
        var exp = 254
        while (exp > 0) {
            if ((exp and 1) != 0) res = gfMul(res, base)
            base = gfMul(base, base)
            exp = exp ushr 1
        }
        return res
    }
}
