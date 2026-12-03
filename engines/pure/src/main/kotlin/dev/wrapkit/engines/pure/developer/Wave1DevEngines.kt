package dev.wrapkit.engines.pure.developer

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
import dev.wrapkit.engines.pure.PureJsonFormats
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.math.BigInteger
import java.net.InetAddress
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Explains 5-field POSIX cron schedules and computes upcoming execution timestamps. */
class CronExplainerEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "cron-explainer",
        title = "Cron Schedule Explainer",
        subtitle = "Decode 5-field cron expressions and preview next 10 run times",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Time & IDs",
        relatedToolIds = persistentListOf("timestamp-converter", "date-diff-workdays"),
        keywords = persistentListOf("cron", "crontab", "schedule", "timer", "interval"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "tz",
                label = "Preview Zone",
                defaultKey = "utc",
                choices = listOf(ChoiceItem("utc", "UTC"), ChoiceItem("local", "Device Local")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "*/15 9-17 * * 1-5" }
        val opts = extractOptions(input)
        val expr = when (raw.lowercase(Locale.US)) {
            "@hourly" -> "0 * * * *"
            "@daily", "@midnight" -> "0 0 * * *"
            "@weekly" -> "0 0 * * 0"
            "@monthly" -> "0 0 1 * *"
            "@yearly", "@annually" -> "0 0 1 1 *"
            else -> raw
        }
        val fields = expr.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (fields.size != 5) {
            return ToolResult.Failure(
                "Expected 5 fields (min hour dom month dow) or @hourly/@daily/@weekly/@monthly/@yearly.",
                "CRON_FORMAT_ERROR",
            )
        }
        val mins = parseCronField(fields[0], 0, 59) ?: return cronFieldErr("minute", fields[0])
        val hours = parseCronField(fields[1], 0, 23) ?: return cronFieldErr("hour", fields[1])
        val doms = parseCronField(fields[2], 1, 31) ?: return cronFieldErr("day-of-month", fields[2])
        val months = parseCronField(fields[3], 1, 12) ?: return cronFieldErr("month", fields[3])
        val dows = parseCronField(fields[4], 0, 7)?.map { if (it == 7) 0 else it }?.toSet()
            ?: return cronFieldErr("day-of-week", fields[4])

        val zone = if (opts["tz"] == "local") java.time.ZoneId.systemDefault() else ZoneOffset.UTC
        val runs = computeNextRuns(ZonedDateTime.now(zone), mins, hours, doms, months, dows, context)
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")
        val breakdown = listOf(
            "Expression" to expr,
            "Minutes" to fields[0],
            "Hours" to fields[1],
            "Day of Month" to fields[2],
            "Months" to fields[3],
            "Day of Week" to fields[4],
        )
        val runPairs = runs.mapIndexed { idx, dt -> "Run #${idx + 1}" to fmt.format(dt) }
        val summary = (breakdown + runPairs).joinToString("\n") { "${it.first}: ${it.second}" }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "CRON SCHEDULE BREAKDOWN",
                sections = listOf(
                    InspectorSection("FIELDS", breakdown),
                    InspectorSection("NEXT 10 EXECUTIONS (${zone.id})", runPairs),
                ),
                rawSummaryText = summary,
            ),
        )
    }

    private fun cronFieldErr(name: String, tok: String): ToolResult.Failure =
        ToolResult.Failure("Invalid cron $name token: '$tok'", "CRON_FIELD_ERROR")

    private fun parseCronField(field: String, min: Int, max: Int): Set<Int>? {
        val result = linkedSetOf<Int>()
        for (part in field.split(',')) {
            val vals = parseSingleCronToken(part, min, max) ?: return null
            result += vals
        }
        return result.ifEmpty { null }
    }

    private fun parseSingleCronToken(part: String, min: Int, max: Int): List<Int>? {
        val slashParts = part.split('/')
        if (slashParts.size > 2) return null
        val step = if (slashParts.size == 2) slashParts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null else 1
        val base = slashParts[0]
        val bounds: IntRange? = when {
            base == "*" -> min..max
            '-' in base -> {
                val p = base.split('-')
                val lo = p.getOrNull(0)?.toIntOrNull()
                val hi = p.getOrNull(1)?.toIntOrNull()
                if (lo != null && hi != null && lo >= min && hi <= max && lo <= hi) lo..hi else null
            }
            else -> base.toIntOrNull()?.takeIf { it in min..max }?.let { if (slashParts.size == 2) it..max else it..it }
        }
        if (bounds == null) return null
        val list = mutableListOf<Int>()
        var cur = bounds.first
        while (cur <= bounds.last) {
            list += cur
            cur += step
        }
        return list
    }

    private fun computeNextRuns(
        start: ZonedDateTime,
        mins: Set<Int>,
        hours: Set<Int>,
        doms: Set<Int>,
        months: Set<Int>,
        dows: Set<Int>,
        context: ToolExecutionContext,
    ): List<ZonedDateTime> {
        val out = mutableListOf<ZonedDateTime>()
        var cursor = start.withSecond(0).withNano(0).plusMinutes(1)
        val limit = cursor.plusYears(2)
        while (out.size < 10 && cursor.isBefore(limit)) {
            context.checkCancelled()
            val month = cursor.monthValue
            if (month !in months) {
                cursor = cursor.plusMonths(1).withDayOfMonth(1).withHour(0).withMinute(0)
                continue
            }
            val dowZeroSun = cursor.dayOfWeek.value % 7
            if (cursor.dayOfMonth !in doms || dowZeroSun !in dows) {
                cursor = cursor.plusDays(1).withHour(0).withMinute(0)
                continue
            }
            if (cursor.hour !in hours) {
                cursor = cursor.plusHours(1).withMinute(0)
                continue
            }
            if (cursor.minute in mins) {
                out += cursor
            }
            cursor = cursor.plusMinutes(1)
        }
        return out
    }
}

/** Calculates IPv4 CIDR subnets, host ranges, netmask/wildcard, and basic IPv6 prefix bounds. */
class CidrSubnetEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "cidr-subnet-calc",
        title = "CIDR & IP Subnet Calc",
        subtitle = "Compute IPv4/IPv6 network, broadcast, mask, usable host range, and subnet splits",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Networking",
        relatedToolIds = persistentListOf("curl-command-parser", "chmod-calculator"),
        keywords = persistentListOf("ip", "ipv4", "ipv6", "cidr", "subnet", "netmask", "network"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "split_bits",
                label = "Subnet Split Preview",
                defaultKey = "2",
                choices = listOf(
                    ChoiceItem("0", "None"),
                    ChoiceItem("1", "Split into 2 subnets (+1 bit)"),
                    ChoiceItem("2", "Split into 4 subnets (+2 bits)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "192.168.10.25/24" }
        val splitBits = extractOptions(input)["split_bits"]?.toIntOrNull() ?: 2
        val parts = raw.split('/')
        val ipStr = parts[0].trim()
        val addr = runCatching { InetAddress.getByName(ipStr) }.getOrNull()
            ?: return ToolResult.Failure("Invalid IPv4 or IPv6 address: $ipStr", "IP_PARSE_ERROR")
        val bytes = addr.address
        if (bytes.size == 4) {
            val prefix = (parts.getOrNull(1)?.toIntOrNull() ?: 32)
            if (prefix !in 0..32) return ToolResult.Failure("IPv4 CIDR prefix must be 0..32.", "CIDR_RANGE_ERROR")
            return buildIpv4Result(bytes, prefix, splitBits)
        }
        val prefix6 = parts.getOrNull(1)?.toIntOrNull() ?: 64
        if (prefix6 !in 0..128) return ToolResult.Failure("IPv6 CIDR prefix must be 0..128.", "CIDR_RANGE_ERROR")
        return buildIpv6Result(bytes, prefix6)
    }

    private fun buildIpv4Result(bytes: ByteArray, prefix: Int, splitBits: Int): ToolResult.Success<ToolOutput.StructuredInspectorResult> {
        val ipLong = bytes.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFFL) }
        val maskLong = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val network = ipLong and maskLong
        val broadcast = network or wildcardLong
        val total = 1L shl (32 - prefix)
        val firstHost = if (prefix >= 31) network else network + 1L
        val lastHost = if (prefix >= 31) broadcast else broadcast - 1L
        val usable = when {
            prefix == 32 -> 1L
            prefix == 31 -> 2L
            else -> (total - 2L).coerceAtLeast(0L)
        }
        val entries = listOf(
            "CIDR Block" to "${longToIp(network)}/$prefix",
            "Netmask" to longToIp(maskLong),
            "Wildcard Mask" to longToIp(wildcardLong),
            "Network Address" to longToIp(network),
            "Broadcast Address" to longToIp(broadcast),
            "Usable Host Range" to "${longToIp(firstHost)} – ${longToIp(lastHost)}",
            "Usable Hosts / Total" to "$usable / $total",
            "IP Class / Scope" to classifyIpv4(ipLong),
        )
        val sections = mutableListOf(InspectorSection("IPV4 SUBNET SUMMARY", entries))
        val targetPrefix = prefix + splitBits
        if (splitBits > 0 && targetPrefix <= 32) {
            val childCount = 1 shl splitBits
            val step = 1L shl (32 - targetPrefix)
            val subEntries = (0 until childCount).map { i ->
                val subNet = network + i * step
                val subEnd = subNet + step - 1L
                "Subnet #${i + 1}" to "${longToIp(subNet)}/$targetPrefix (${longToIp(subNet)} – ${longToIp(subEnd)})"
            }
            sections += InspectorSection("SUBNET SPLIT (/$targetPrefix)", subEntries)
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "CIDR NETWORK CALCULATOR",
                sections = sections,
                rawSummaryText = sections.flatMap { it.entries }.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun buildIpv6Result(bytes: ByteArray, prefix: Int): ToolResult.Success<ToolOutput.StructuredInspectorResult> {
        val rawInt = BigInteger(1, bytes)
        val hostBits = 128 - prefix
        val mask = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE).shiftRight(hostBits).shiftLeft(hostBits)
        val net = rawInt.and(mask)
        val end = net.or(BigInteger.ONE.shiftLeft(hostBits).subtract(BigInteger.ONE))
        val netAddr = bigIntToIpv6String(net)
        val endAddr = bigIntToIpv6String(end)
        val entries = listOf(
            "Prefix" to "$netAddr/$prefix",
            "First Address" to netAddr,
            "Last Address" to endAddr,
            "Total Addresses" to "2^$hostBits (${BigInteger.TWO.pow(hostBits)})",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "IPV6 PREFIX CALCULATOR",
                sections = listOf(InspectorSection("IPV6 SUBNET SUMMARY", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun longToIp(v: Long): String =
        "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

    private fun bigIntToIpv6String(v: BigInteger): String {
        val raw = v.toByteArray()
        val padded = ByteArray(16)
        val copyLen = minOf(16, raw.size)
        System.arraycopy(raw, raw.size - copyLen, padded, 16 - copyLen, copyLen)
        return InetAddress.getByAddress(padded).hostAddress.orEmpty()
    }

    private fun classifyIpv4(ip: Long): String {
        val a = (ip ushr 24) and 0xFF
        val b = (ip ushr 16) and 0xFF
        return when {
            a == 10L || (a == 172L && b in 16..31) || (a == 192L && b == 168L) -> "RFC 1918 Private"
            a == 127L -> "Loopback"
            a == 169L && b == 254L -> "Link-Local (APIPA)"
            a == 100L && b in 64..127 -> "Carrier-Grade NAT (RFC 6598)"
            a in 224..239 -> "Multicast"
            else -> "Public / Routable"
        }
    }
}

/** Converts Unix file permission bitmasks between octal (e.g. 0755) and symbolic (rwxr-xr-x). */
class ChmodCalculatorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "chmod-calculator",
        title = "Chmod Permission Calc",
        subtitle = "Convert Unix octal (755), symbolic (rwxr-xr-x), and chmod shell flags",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Networking",
        relatedToolIds = persistentListOf("cidr-subnet-calc", "cron-explainer"),
        keywords = persistentListOf("chmod", "unix", "linux", "permissions", "octal", "rwx"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "755" }
        val mode = parsePermissionMode(raw)
            ?: return ToolResult.Failure("Enter a 3- or 4-digit octal mode (e.g. 755, 0644) or symbolic string (rwxr-xr-x).", "CHMOD_PARSE_ERROR")
        val octal4 = String.format(Locale.US, "%04o", mode)
        val octal3 = octal4.takeLast(3)
        val symbolic = formatSymbolic(mode)
        val specialFlags = buildList {
            if ((mode and 0x800) != 0) add("setuid (4000)")
            if ((mode and 0x400) != 0) add("setgid (2000)")
            if ((mode and 0x200) != 0) add("sticky bit (1000)")
        }.ifEmpty { listOf("None") }

        val entries = listOf(
            "Octal Mode" to "$octal3 (full $octal4)",
            "Symbolic Mode" to symbolic,
            "Owner (u)" to triadSummary((mode ushr 6) and 7),
            "Group (g)" to triadSummary((mode ushr 3) and 7),
            "Public / Others (o)" to triadSummary(mode and 7),
            "Special Bits" to specialFlags.joinToString(", "),
            "Command" to "chmod $octal3 <target>",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "UNIX FILE PERMISSIONS",
                sections = listOf(InspectorSection("CHMOD BREAKDOWN", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun parsePermissionMode(raw: String): Int? {
        val cleaned = raw.removePrefix("-").removePrefix("d").removePrefix("l").trim()
        if (cleaned.matches(Regex("^[0-7]{3,4}$"))) return cleaned.toInt(8)
        if (cleaned.length != 9) return null
        val u = parseTriad(cleaned.substring(0, 3), setOf('s', 'S'))
        val g = parseTriad(cleaned.substring(3, 6), setOf('s', 'S'))
        val o = parseTriad(cleaned.substring(6, 9), setOf('t', 'T'))
        return if (u != null && g != null && o != null) {
            ((u.first shl 6) or (g.first shl 3) or o.first) or
                ((if (u.second) 0x800 else 0) or (if (g.second) 0x400 else 0) or (if (o.second) 0x200 else 0))
        } else {
            null
        }
    }

    private fun parseTriad(triad: String, specialChars: Set<Char>): Pair<Int, Boolean>? {
        var bits = 0
        var special = false
        val validR = triad[0] == 'r' || triad[0] == '-'
        val validW = triad[1] == 'w' || triad[1] == '-'
        if (!validR || !validW) return null
        if (triad[0] == 'r') bits = bits or 4
        if (triad[1] == 'w') bits = bits or 2
        val validX = when {
            triad[2] == 'x' -> { bits = bits or 1; true }
            triad[2] in specialChars -> {
                special = true
                if (triad[2].isLowerCase()) bits = bits or 1
                true
            }
            triad[2] == '-' -> true
            else -> false
        }
        return if (validX) bits to special else null
    }

    private fun formatSymbolic(mode: Int): String = buildString {
        append(if ((mode and 0x100) != 0) 'r' else '-')
        append(if ((mode and 0x080) != 0) 'w' else '-')
        append(
            when {
                (mode and 0x800) != 0 && (mode and 0x040) != 0 -> 's'
                (mode and 0x800) != 0 -> 'S'
                (mode and 0x040) != 0 -> 'x'
                else -> '-'
            },
        )
        append(if ((mode and 0x020) != 0) 'r' else '-')
        append(if ((mode and 0x010) != 0) 'w' else '-')
        append(
            when {
                (mode and 0x400) != 0 && (mode and 0x008) != 0 -> 's'
                (mode and 0x400) != 0 -> 'S'
                (mode and 0x008) != 0 -> 'x'
                else -> '-'
            },
        )
        append(if ((mode and 0x004) != 0) 'r' else '-')
        append(if ((mode and 0x002) != 0) 'w' else '-')
        append(
            when {
                (mode and 0x200) != 0 && (mode and 0x001) != 0 -> 't'
                (mode and 0x200) != 0 -> 'T'
                (mode and 0x001) != 0 -> 'x'
                else -> '-'
            },
        )
    }

    private fun triadSummary(v: Int): String {
        val perms = buildList {
            if ((v and 4) != 0) add("Read")
            if ((v and 2) != 0) add("Write")
            if ((v and 1) != 0) add("Execute")
        }
        return if (perms.isEmpty()) "None (0)" else "${perms.joinToString(" + ")} ($v)"
    }
}

/** Converts between .env, INI/.properties, TOML tables, and JSON config objects offline. */
class EnvIniTomlConverterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "env-ini-toml-converter",
        title = ".env / INI / TOML Converter",
        subtitle = "Convert key-value config files between .env, INI, TOML, and JSON",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.JSON),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Formats",
        relatedToolIds = persistentListOf("yaml-json-converter", "json-formatter"),
        keywords = persistentListOf("env", "dotenv", "ini", "toml", "properties", "config"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "target",
                label = "Output Format",
                defaultKey = "json",
                choices = listOf(
                    ChoiceItem("json", "JSON"),
                    ChoiceItem("env", ".env"),
                    ChoiceItem("ini", "INI"),
                    ChoiceItem("toml", "TOML"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val target = extractOptions(input)["target"] ?: "json"
        val map = parseConfigToSections(raw)
        if (map.isEmpty()) {
            return ToolResult.Failure("No valid config entries found.", "CONFIG_PARSE_ERROR")
        }
        val flat = linkedMapOf<String, String>()
        map.forEach { (section, pairs) ->
            pairs.forEach { (k, v) ->
                val fullKey = if (section.isEmpty()) k else "$section.$k"
                flat[fullKey] = v
            }
        }
        val result = when (target) {
            "env" -> flat.entries.joinToString("\n") { (k, v) ->
                val envKey = k.uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "_")
                val quoted = if (v.any { it.isWhitespace() || it == '#' }) "\"${v.replace("\"", "\\\"")}\"" else v
                "$envKey=$quoted"
            }
            "ini" -> formatSectioned(map, quoteStrings = false)
            "toml" -> formatSectioned(map, quoteStrings = true)
            else -> formatJsonSections(map)
        }
        return successText(
            text = result,
            format = target.uppercase(Locale.US),
            metrics = listOf(MetricItem("Keys", "${flat.size}"), MetricItem("Sections", "${map.keys.count { it.isNotEmpty() }}")),
        )
    }

    private fun formatSectioned(sections: Map<String, Map<String, String>>, quoteStrings: Boolean): String = buildString {
        sections.forEach { (sec, kvs) ->
            if (sec.isNotEmpty()) appendLine("[$sec]")
            kvs.forEach { (k, v) ->
                val valStr = if (quoteStrings && v.toLongOrNull() == null && v != "true" && v != "false") {
                    "\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""
                } else {
                    v
                }
                appendLine("$k = $valStr")
            }
            if (kvs.isNotEmpty()) appendLine()
        }
    }.trim()

    private fun formatJsonSections(sections: Map<String, Map<String, String>>): String {
        val root = buildJsonObject {
            val top = sections[""].orEmpty()
            top.forEach { (k, v) -> put(k, toTypedJsonPrimitive(v)) }
            sections.filterKeys { it.isNotEmpty() }.forEach { (sec, kvs) ->
                put(sec, buildJsonObject { kvs.forEach { (k, v) -> put(k, toTypedJsonPrimitive(v)) } })
            }
        }
        return PureJsonFormats.PRETTY_2.encodeToString(JsonObject.serializer(), root)
    }

    private fun toTypedJsonPrimitive(v: String): JsonPrimitive {
        if (v == "true" || v == "false") return JsonPrimitive(v.toBooleanStrict())
        v.toLongOrNull()?.let { return JsonPrimitive(it) }
        v.toDoubleOrNull()?.let { return JsonPrimitive(it) }
        return JsonPrimitive(v)
    }

    private fun parseConfigToSections(raw: String): Map<String, LinkedHashMap<String, String>> {
        val sections = linkedMapOf<String, LinkedHashMap<String, String>>()
        if (raw.startsWith("{")) {
            val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            if (obj != null) {
                val rootMap = linkedMapOf<String, String>()
                obj.forEach { (k, elem) ->
                    if (elem is JsonObject) {
                        val sub = sections.getOrPut(k) { linkedMapOf() }
                        elem.forEach { (sk, sv) -> sub[sk] = jsonValToStr(sv) }
                    } else {
                        rootMap[k] = jsonValToStr(elem)
                    }
                }
                if (rootMap.isNotEmpty()) sections[""] = rootMap
                return sections
            }
        }
        var activeSection = ""
        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                activeSection = line.substring(1, line.length - 1).trim()
                sections.getOrPut(activeSection) { linkedMapOf() }
                continue
            }
            val cleaned = if (line.startsWith("export ")) line.removePrefix("export ").trim() else line
            val eq = cleaned.indexOf('=')
            val colon = cleaned.indexOf(':')
            val sepIdx = when {
                eq > 0 && colon > 0 -> minOf(eq, colon)
                eq > 0 -> eq
                else -> colon
            }
            if (sepIdx <= 0) continue
            val k = cleaned.substring(0, sepIdx).trim()
            var v = cleaned.substring(sepIdx + 1).trim()
            if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                v = v.substring(1, v.length - 1)
            }
            sections.getOrPut(activeSection) { linkedMapOf() }[k] = v
        }
        return sections
    }

    private fun jsonValToStr(e: JsonElement): String = when (e) {
        is JsonNull -> ""
        is JsonPrimitive -> e.content
        else -> e.toString()
    }
}

/** Parses pasted cURL shell commands strictly offline into method, URL, headers, query params, and body. */
class CurlParserEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "curl-command-parser",
        title = "cURL Command Inspector",
        subtitle = "Parse pasted curl commands offline into URL, headers, query args, and JSON body",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Networking",
        relatedToolIds = persistentListOf("url-codec", "json-formatter", "jwt-inspector"),
        keywords = persistentListOf("curl", "http", "headers", "api", "request", "parse"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).replace("\\\r\n", " ").replace("\\\n", " ")
        val tokens = tokenizeShellArgs(raw)
        if (tokens.isEmpty()) {
            return ToolResult.Failure("Paste a curl command to inspect.", "CURL_EMPTY")
        }
        var method: String? = null
        var url = ""
        val headers = mutableListOf<Pair<String, String>>()
        val bodies = mutableListOf<String>()
        var idx = if (tokens.first() == "curl") 1 else 0
        while (idx < tokens.size) {
            val tok = tokens[idx]
            when (tok) {
                "-X", "--request" -> {
                    method = tokens.getOrNull(idx + 1)?.uppercase(Locale.US)
                    idx += 2
                }
                "-H", "--header" -> {
                    tokens.getOrNull(idx + 1)?.let { h ->
                        val c = h.indexOf(':')
                        if (c > 0) headers += h.substring(0, c).trim() to h.substring(c + 1).trim()
                    }
                    idx += 2
                }
                "-d", "--data", "--data-raw", "--data-binary", "--data-urlencode" -> {
                    tokens.getOrNull(idx + 1)?.let { bodies += it }
                    idx += 2
                }
                "-u", "--user" -> {
                    tokens.getOrNull(idx + 1)?.let { headers += "Basic Auth" to "${it.substringBefore(':')}:••••" }
                    idx += 2
                }
                else -> {
                    if (!tok.startsWith("-") && (tok.startsWith("http://", true) || tok.startsWith("https://", true) || url.isEmpty())) {
                        url = tok
                    }
                    idx++
                }
            }
        }
        val finalMethod = method ?: if (bodies.isNotEmpty()) "POST" else "GET"
        val sections = mutableListOf(
            InspectorSection("REQUEST LINE", listOf("Method" to finalMethod, "URL" to (url.ifEmpty { "(not found)" }))),
        )
        if (url.contains('?')) {
            val qPairs = url.substringAfter('?').split('&').filter { it.isNotEmpty() }.map {
                it.substringBefore('=') to it.substringAfter('=', "")
            }
            if (qPairs.isNotEmpty()) sections += InspectorSection("QUERY PARAMETERS", qPairs)
        }
        if (headers.isNotEmpty()) sections += InspectorSection("HEADERS", headers)
        if (bodies.isNotEmpty()) {
            val bodyRaw = bodies.joinToString("\n")
            val formatted = runCatching {
                PureJsonFormats.PRETTY_2.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(bodyRaw))
            }.getOrDefault(bodyRaw)
            sections += InspectorSection("BODY PAYLOAD", listOf("Payload" to formatted))
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "CURL REQUEST BREAKDOWN",
                sections = sections,
                rawSummaryText = sections.flatMap { s -> s.entries.map { "[${s.title}] ${it.first}: ${it.second}" } }.joinToString("\n"),
            ),
        )
    }

    private fun tokenizeShellArgs(src: String): List<String> {
        val args = mutableListOf<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < src.length) {
            val ch = src[i]
            if (quote != null) {
                if (ch == quote) quote = null else if (ch == '\\' && quote == '"' && i + 1 < src.length) cur.append(src[++i]) else cur.append(ch)
            } else {
                when {
                    ch == '\'' || ch == '"' -> quote = ch
                    ch.isWhitespace() -> if (cur.isNotEmpty()) { args += cur.toString(); cur.clear() }
                    ch == '\\' && i + 1 < src.length -> cur.append(src[++i])
                    else -> cur.append(ch)
                }
            }
            i++
        }
        if (cur.isNotEmpty()) args += cur.toString()
        return args
    }
}

/** Offline searchable reference for HTTP status codes and MIME file types. */
class HttpStatusMimeRefEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "http-status-mime-ref",
        title = "HTTP Status & MIME Guide",
        subtitle = "Instant offline filterable lookup for HTTP status codes and MIME types",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Networking",
        keywords = persistentListOf("http", "status", "mime", "404", "429", "502", "content-type"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val q = extractTextPayload(input, context).trim().lowercase(Locale.US)
        val statuses = HTTP_CODES.filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
        val mimes = MIME_TYPES.filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
        val sections = buildList {
            if (statuses.isNotEmpty()) add(InspectorSection("HTTP STATUS CODES (${statuses.size})", statuses))
            if (mimes.isNotEmpty()) add(InspectorSection("MIME TYPES (${mimes.size})", mimes))
        }.ifEmpty {
            listOf(InspectorSection("NO MATCHES", listOf("Query" to "No HTTP status or MIME entry matched '$q'.")))
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "HTTP & MIME REFERENCE",
                sections = sections,
                rawSummaryText = (statuses + mimes).joinToString("\n") { "${it.first} -> ${it.second}" },
            ),
        )
    }

    private companion object {
        val HTTP_CODES = listOf(
            "100 Continue" to "Client should continue sending request body",
            "101 Switching Protocols" to "Upgrade acknowledged (WebSocket / HTTP2)",
            "200 OK" to "Standard successful HTTP response",
            "201 Created" to "New resource created via POST/PUT",
            "204 No Content" to "Success with intentionally empty response body",
            "206 Partial Content" to "Byte-range download slice returned",
            "301 Moved Permanently" to "Permanent URI redirect; caches updated",
            "302 Found" to "Temporary redirect (commonly POST->GET)",
            "304 Not Modified" to "Cached ETag / If-Modified-Since match",
            "307 Temporary Redirect" to "Temporary redirect preserving HTTP method",
            "308 Permanent Redirect" to "Permanent redirect preserving HTTP method",
            "400 Bad Request" to "Malformed syntax, invalid parameters, or body",
            "401 Unauthorized" to "Authentication token/credentials missing or invalid",
            "403 Forbidden" to "Authenticated but lacks authorization ACL",
            "404 Not Found" to "Target endpoint or resource does not exist",
            "405 Method Not Allowed" to "HTTP verb unsupported on this resource",
            "409 Conflict" to "State / unique-key / version edit conflict",
            "413 Content Too Large" to "Request payload exceeds server limit",
            "415 Unsupported Media Type" to "Content-Type MIME format rejected",
            "422 Unprocessable Content" to "Syntax valid, semantic validation failed",
            "429 Too Many Requests" to "Rate-limit quota exceeded (check Retry-After)",
            "500 Internal Server Error" to "Unhandled server failure",
            "502 Bad Gateway" to "Upstream proxy received invalid response",
            "503 Service Unavailable" to "Overloaded or scheduled maintenance downtime",
            "504 Gateway Timeout" to "Upstream service timed out responding",
        )
        val MIME_TYPES = listOf(
            ".json" to "application/json",
            ".pdf" to "application/pdf",
            ".zip" to "application/zip",
            ".csv" to "text/csv",
            ".txt" to "text/plain; charset=utf-8",
            ".html" to "text/html",
            ".svg" to "image/svg+xml",
            ".png" to "image/png",
            ".jpg / .jpeg" to "image/jpeg",
            ".webp" to "image/webp",
            ".gif" to "image/gif",
            ".mp4" to "video/mp4",
            ".m4a / .aac" to "audio/mp4 / audio/aac",
            ".wav" to "audio/wav",
            ".xml" to "application/xml",
            ".yaml" to "application/yaml",
            ".wasm" to "application/wasm",
            ".bin" to "application/octet-stream",
        )
    }
}

/** Converts integers across Binary, Octal, Decimal, Hex and inspects ASCII/UTF-8 bytes. */
class NumberBaseAsciiEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "number-base-ascii",
        title = "Base Converter & ASCII/UTF-8",
        subtitle = "Convert Dec/Hex/Bin/Oct values and inspect UTF-8 byte encodings",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Encoding",
        relatedToolIds = persistentListOf("base64-codec", "hash-generator"),
        keywords = persistentListOf("binary", "hex", "octal", "decimal", "ascii", "utf8", "radix"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "input_mode",
                label = "Interpret Input As",
                defaultKey = "auto",
                choices = listOf(
                    ChoiceItem("auto", "Auto Number (0x / 0b / dec) or Text"),
                    ChoiceItem("dec", "Decimal Integer"),
                    ChoiceItem("hex", "Hexadecimal"),
                    ChoiceItem("bin", "Binary"),
                    ChoiceItem("oct", "Octal"),
                    ChoiceItem("utf8", "UTF-8 Text Bytes"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim()
        val mode = extractOptions(input)["input_mode"] ?: "auto"
        val parsedNum: BigInteger? = when (mode) {
            "dec" -> raw.toBigIntegerOrNull()
            "hex" -> raw.removePrefix("0x").removePrefix("0X").toBigIntegerOrNull(16)
            "bin" -> raw.removePrefix("0b").removePrefix("0B").toBigIntegerOrNull(2)
            "oct" -> raw.removePrefix("0o").removePrefix("0O").toBigIntegerOrNull(8)
            "utf8" -> null
            else -> when {
                raw.startsWith("0x", true) -> raw.substring(2).toBigIntegerOrNull(16)
                raw.startsWith("0b", true) -> raw.substring(2).toBigIntegerOrNull(2)
                raw.startsWith("0o", true) -> raw.substring(2).toBigIntegerOrNull(8)
                else -> raw.toBigIntegerOrNull()
            }
        }
        val sections = mutableListOf<InspectorSection>()
        if (parsedNum != null) {
            val hexStr = parsedNum.toString(16).uppercase(Locale.US)
            val binStr = parsedNum.toString(2)
            sections += InspectorSection(
                "RADIX CONVERSIONS",
                listOf(
                    "Decimal (Base 10)" to parsedNum.toString(10),
                    "Hexadecimal (Base 16)" to "0x$hexStr",
                    "Binary (Base 2)" to "0b${binStr.chunked(4).joinToString("_")}",
                    "Octal (Base 8)" to "0o${parsedNum.toString(8)}",
                    "Bit Width" to "${parsedNum.bitLength()} bits",
                ),
            )
        } else if (mode != "auto" && mode != "utf8") {
            return ToolResult.Failure("Input '$raw' is not a valid $mode number.", "RADIX_PARSE_ERROR")
        }
        val bytes = raw.encodeToByteArray()
        val utfEntries = listOf(
            "Byte Length" to "${bytes.size} bytes",
            "Hex Bytes" to bytes.take(128).joinToString(" ") { String.format(Locale.US, "%02X", it) },
            "Code Points" to raw.codePoints().toArray().take(32).joinToString(" ") { cp ->
                String.format(Locale.US, "U+%04X", cp)
            },
        )
        sections += InspectorSection("UTF-8 & CODE POINTS", utfEntries)
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "RADIX & ENCODING INSPECTOR",
                sections = sections,
                rawSummaryText = sections.flatMap { it.entries }.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Escapes or unescapes JSON strings, HTML/XML entities, CSV fields, Shell args, and Regex patterns. */
class EscapeUnescapeEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "escape-unescape-codec",
        title = "Escape & Unescape Codec",
        subtitle = "Escape or unescape JSON, HTML/XML, CSV RFC-4180, Shell, and Regex strings",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Encoding",
        relatedToolIds = persistentListOf("url-codec", "base64-codec"),
        keywords = persistentListOf("escape", "unescape", "html", "json", "csv", "shell", "regex"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "flavor",
                label = "Format",
                defaultKey = "json",
                choices = listOf(
                    ChoiceItem("json", "JSON String"),
                    ChoiceItem("html", "HTML / XML Entities"),
                    ChoiceItem("csv", "CSV Field"),
                    ChoiceItem("shell", "POSIX Shell"),
                    ChoiceItem("regex", "Regex Literal"),
                ),
            ),
            ToolOptionSpec.Choice(
                key = "direction",
                label = "Mode",
                defaultKey = "escape",
                choices = listOf(ChoiceItem("escape", "Escape"), ChoiceItem("unescape", "Unescape")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val flavor = opts["flavor"] ?: "json"
        val dir = opts["direction"] ?: "escape"
        val result = when (flavor to dir) {
            "json" to "escape" -> Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(raw)).removeSurrounding("\"")
            "json" to "unescape" -> runCatching {
                val p = Json.parseToJsonElement("\"$raw\"") as JsonPrimitive
                p.content
            }.getOrElse { return ToolResult.Failure("Invalid JSON escape sequence.", "JSON_UNESCAPE_ERROR") }
            "html" to "escape" -> raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;")
            "html" to "unescape" -> raw.replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            "csv" to "escape" -> "\"${raw.replace("\"", "\"\"")}\""
            "csv" to "unescape" -> raw.trim().removeSurrounding("\"").replace("\"\"", "\"")
            "shell" to "escape" -> "'${raw.replace("'", "'\\''")}'"
            "shell" to "unescape" -> raw.trim().removeSurrounding("'").replace("'\\''", "'")
            "regex" to "escape" -> Regex.escape(raw)
            else -> raw.replace(Regex("\\\\([\\\\.^$|?*+()\\[\\]{}])"), "$1")
        }
        return successText(
            text = result,
            format = "${flavor.uppercase(Locale.US)} ${dir.uppercase(Locale.US)}",
            metrics = listOf(MetricItem("Chars", "${result.length}")),
        )
    }
}

/** Deterministically sorts JSON object keys alphabetically, minifies, or flattens dot-notation keys. */
class JsonMinifySortEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "json-minify-sort",
        title = "JSON Key Sorter & Flattener",
        subtitle = "Sort JSON object keys recursively, compact minify, or flatten dot.paths",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.JSON, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.JSON,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Formats",
        relatedToolIds = persistentListOf("json-formatter", "json-diff"),
        keywords = persistentListOf("json", "sort", "minify", "flatten", "canonical"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "op",
                label = "Operation",
                defaultKey = "sort_pretty",
                choices = listOf(
                    ChoiceItem("sort_pretty", "Sort Keys (Pretty)"),
                    ChoiceItem("minify", "Sort Keys & Minify"),
                    ChoiceItem("flatten", "Flatten to dot.notation"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val op = extractOptions(input)["op"] ?: "sort_pretty"
        val elem = runCatching { Json.parseToJsonElement(raw) }.getOrElse { err ->
            return ToolResult.Failure("Invalid JSON: ${err.message}", "JSON_PARSE_ERROR")
        }
        val sorted = sortJson(elem)
        val out = when (op) {
            "minify" -> Json.encodeToString(JsonElement.serializer(), sorted)
            "flatten" -> {
                val flat = linkedMapOf<String, JsonElement>()
                flattenJson("", sorted, flat)
                PureJsonFormats.PRETTY_2.encodeToString(JsonObject.serializer(), JsonObject(flat))
            }
            else -> PureJsonFormats.PRETTY_2.encodeToString(JsonElement.serializer(), sorted)
        }
        return successText(
            text = out,
            format = "JSON",
            metrics = listOf(MetricItem("Size", "${out.length} chars")),
        )
    }

    private fun sortJson(elem: JsonElement): JsonElement = when (elem) {
        is JsonObject -> JsonObject(elem.entries.sortedBy { it.key }.associate { it.key to sortJson(it.value) })
        is JsonArray -> JsonArray(elem.map { sortJson(it) })
        else -> elem
    }

    private fun flattenJson(prefix: String, elem: JsonElement, out: MutableMap<String, JsonElement>) {
        when (elem) {
            is JsonObject -> {
                if (elem.isEmpty() && prefix.isNotEmpty()) out[prefix] = elem
                elem.forEach { (k, v) -> flattenJson(if (prefix.isEmpty()) k else "$prefix.$k", v, out) }
            }
            is JsonArray -> {
                if (elem.isEmpty() && prefix.isNotEmpty()) out[prefix] = elem
                elem.forEachIndexed { idx, v -> flattenJson("$prefix[$idx]", v, out) }
            }
            else -> out[prefix.ifEmpty { "value" }] = elem
        }
    }
}
