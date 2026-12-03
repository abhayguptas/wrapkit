package dev.wrapkit.engines.pure.security

import dev.wrapkit.core.model.ChoiceItem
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
import java.security.SecureRandom
import kotlin.math.log2

class PasswordGeneratorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    private val secureRandom = SecureRandom()

    override val definition = ToolDefinition(
        id = "password-generator",
        title = "Password Generator",
        subtitle = "CSPRNG strong random passwords with entropy estimation",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isSensitive = true,
        isFeatured = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("passphrase-generator", "uuid-generator"),
        keywords = persistentListOf("password", "random", "entropy", "csprng"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("length", "Length", min = 8, max = 64, defaultValue = 20, unit = "ch"),
            ToolOptionSpec.IntSlider("count", "Batch Count", min = 1, max = 10, defaultValue = 3),
            ToolOptionSpec.Toggle("upper", "Uppercase (A–Z)", true),
            ToolOptionSpec.Toggle("lower", "Lowercase (a–z)", true),
            ToolOptionSpec.Toggle("digits", "Digits (0–9)", true),
            ToolOptionSpec.Toggle("symbols", "Symbols (!@#\$...)", true),
            ToolOptionSpec.Toggle("noAmbiguous", "Avoid ambiguous (0O1lI)", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        ValidationResult.Valid

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val opts = extractOptions(input)
        val length = (opts["length"]?.toIntOrNull() ?: 20).coerceIn(8, 64)
        val count = (opts["count"]?.toIntOrNull() ?: 3).coerceIn(1, 10)
        val noAmbiguous = opts["noAmbiguous"] != "false"

        val poolBuilder = StringBuilder()
        if (opts["upper"] != "false") poolBuilder.append("ABCDEFGHJKLMNPQRSTUVWXYZ".let { if (noAmbiguous) it else "ABCDEFGHIJKLMNOPQRSTUVWXYZ" })
        if (opts["lower"] != "false") poolBuilder.append("abcdefghijkmnopqrstuvwxyz".let { if (noAmbiguous) it else "abcdefghijklmnopqrstuvwxyz" })
        if (opts["digits"] != "false") poolBuilder.append("23456789".let { if (noAmbiguous) it else "0123456789" })
        if (opts["symbols"] != "false") poolBuilder.append("!@#%^&*-_=+?~")

        val pool = poolBuilder.toString()
        if (pool.isEmpty()) {
            return ToolResult.Failure("Enable at least one character set.", "NO_CHARSET_SELECTED")
        }

        val entropyBits = length * log2(pool.length.toDouble())
        val passwords = (1..count).map {
            context.checkCancelled()
            buildString(length) {
                repeat(length) {
                    append(pool[secureRandom.nextInt(pool.length)])
                }
            }
        }
        val strength = when {
            entropyBits >= 100 -> "Very Strong"
            entropyBits >= 72 -> "Strong"
            entropyBits >= 50 -> "Moderate"
            else -> "Weak"
        }

        return successText(
            text = passwords.joinToString("\n"),
            format = "CSPRNG",
            metrics = listOf(
                MetricItem("Entropy", "${entropyBits.toInt()} bits"),
                MetricItem("Strength", strength),
                MetricItem("Alphabet", "${pool.length} chars"),
            ),
        )
    }
}

class PassphraseGeneratorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    private val secureRandom = SecureRandom()

    override val definition = ToolDefinition(
        id = "passphrase-generator",
        title = "Passphrase Generator",
        subtitle = "Memorable multi-word CSPRNG passphrases generated offline",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isSensitive = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("password-generator"),
        keywords = persistentListOf("passphrase", "diceware", "words", "memorable"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("words", "Words", min = 3, max = 10, defaultValue = 5),
            ToolOptionSpec.Choice(
                key = "separator",
                label = "Separator",
                defaultKey = "-",
                choices = listOf(
                    ChoiceItem("-", "Hyphen (-)"),
                    ChoiceItem(".", "Dot (.)"),
                    ChoiceItem("_", "Underscore (_)"),
                    ChoiceItem(" ", "Space"),
                ),
            ),
            ToolOptionSpec.Toggle("capitalize", "Capitalize Words", true),
            ToolOptionSpec.Toggle("addDigit", "Append Random Number", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        ValidationResult.Valid

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val opts = extractOptions(input)
        val wordCount = (opts["words"]?.toIntOrNull() ?: 5).coerceIn(3, 10)
        val sep = opts["separator"] ?: "-"
        val capitalize = opts["capitalize"] != "false"
        val addDigit = opts["addDigit"] != "false"

        val phrases = (1..3).map {
            context.checkCancelled()
            val picked = (1..wordCount).map {
                var w = OFFLINE_WORDLIST[secureRandom.nextInt(OFFLINE_WORDLIST.size)]
                if (capitalize) w = w.replaceFirstChar { c -> c.uppercaseChar() }
                w
            }
            val base = picked.joinToString(sep)
            if (addDigit) "$base${secureRandom.nextInt(90) + 10}" else base
        }

        val entropyBits = (wordCount * log2(OFFLINE_WORDLIST.size.toDouble()) + if (addDigit) 6.5 else 0.0).toInt()
        return successText(
            text = phrases.joinToString("\n"),
            format = "PASSPHRASE",
            metrics = listOf(
                MetricItem("Wordlist", "${OFFLINE_WORDLIST.size} words"),
                MetricItem("Entropy", "~$entropyBits bits"),
            ),
        )
    }

    companion object {
        private val OFFLINE_WORDLIST = listOf(
            "acorn", "adobe", "agate", "alder", "amber", "anchor", "anise", "anvil", "apex", "apricot",
            "arbor", "arctic", "argon", "armor", "arrow", "aspen", "atlas", "atoll", "atom", "aurora",
            "autumn", "avenue", "badge", "bamboo", "banjo", "banner", "banyan", "barley", "basalt", "basin",
            "basket", "beacon", "beaver", "beech", "beetle", "bellow", "bento", "birch", "bison", "blade",
            "bluff", "bonsai", "boulder", "bramble", "brass", "breeze", "briar", "bridge", "bronze", "brook",
            "buckle", "buoy", "canyon", "carbon", "cardamom", "caribou", "carmine", "cascade", "cashew", "cedar",
            "celery", "cement", "chalk", "chamfer", "chisel", "cinder", "citrus", "cliff", "clover", "cobalt",
            "cobble", "comet", "compass", "condor", "copper", "coral", "cornet", "cottage", "cotton", "cougar",
            "crater", "creek", "crest", "crimson", "crocus", "crystal", "cypress", "dagger", "dahlia", "daisy",
            "damask", "delta", "denim", "desert", "diode", "dolphin", "domino", "dorsal", "drift", "drizzle",
            "dune", "dynamo", "eagle", "ebony", "echo", "eclipse", "eddy", "elder", "elm", "ember",
            "emerald", "enamel", "engine", "epoch", "ermine", "estuary", "ether", "falcon", "fathom", "fennel",
            "fern", "ferry", "fiber", "fig", "finch", "fjord", "flannel", "flint", "flora", "flute",
            "forest", "forge", "fossil", "foxglove", "fresco", "frost", "funnel", "gable", "galaxy", "garnet",
            "gazelle", "geyser", "ginger", "glacier", "glade", "gleam", "granite", "gravel", "griffin", "grove",
            "harbor", "harvest", "haven", "hazel", "heather", "helium", "hemlock", "heron", "hickory", "hollow",
            "horizon", "hornet", "hybrid", "icicle", "indigo", "ingot", "inlet", "iodine", "iris", "iron",
            "island", "ivory", "ivy", "jacket", "jade", "jaguar", "jasper", "javelin", "juniper", "kayak",
            "kelp", "kernel", "kestrel", "kettle", "keyhole", "kiln", "kinetic", "kinglet", "kodiak", "lagoon",
            "lantern", "larch", "lark", "laser", "lathe", "laurel", "lava", "ledger", "lemon", "lichen",
            "lilac", "linden", "linen", "lizard", "locus", "lotus", "lumber", "lunar", "lupine", "lynx",
            "magenta", "magnet", "magpie", "mahogany", "mallet", "mammal", "mandarin", "mango", "mantel", "maple",
            "marble", "marigold", "mariner", "marmot", "meadow", "melon", "mercury", "mesa", "meteor", "mica",
            "mimosa", "mineral", "mint", "mirage", "mistle", "monarch", "monolith", "monsoon", "mortar", "mosaic",
            "moss", "muffin", "mulberry", "mustard", "myrtle", "nebula", "nectar", "needle", "neon", "nettle",
            "nickel", "nimbus", "nitrate", "noble", "nocturne", "nomad", "noodle", "nordic", "nutmeg", "oasis",
            "oatmeal", "obsidian", "ocelot", "ochre", "octave", "olive", "omega", "onyx", "opal", "oracle",
            "orange", "orbit", "orchid", "oregano", "oriole", "osprey", "otter", "oxygen", "paddle", "pagoda",
            "palace", "palmetto", "panda", "panther", "papaya", "papyrus", "parable", "parchment", "parsley", "pastel",
            "patina", "pebble", "pecan", "pelican", "pencil", "pepper", "perch", "peridot", "petal", "pewter",
            "phoenix", "photon", "piano", "picnic", "pigeon", "pillar", "pine", "pinnacle", "pioneer", "pistachio",
            "pixel", "planet", "plaster", "plateau", "plover", "plumb", "plume", "pocket", "pointer", "pollen",
            "pomelo", "ponder", "poplar", "porch", "porpoise", "portal", "potash", "prairie", "prism", "prow",
            "puffin", "pumice", "pumpkin", "pyramid", "python", "quail", "quarry", "quartz", "quiver", "radish",
            "rafter", "rainbow", "raisin", "raptor", "rascal", "raven", "redwood", "reed", "reef", "relic",
            "rhino", "ribbon", "ridge", "ripple", "river", "rivet", "robin", "rocket", "rooster", "rosewood",
            "router", "rowboat", "ruby", "rudder", "russet", "sable", "saddle", "saffron", "sage", "salmon",
            "sandal", "sapphire", "sardine", "satchel", "saturn", "savanna", "scarlet", "schooner", "scone", "scoria",
            "scribe", "sculpt", "seagull", "sequoia", "serval", "sesame", "shale", "shamrock", "shelter", "shingle",
            "shrew", "sierra", "signal", "silica", "silver", "siskin", "sketch", "slate", "sleigh", "sloth",
            "smoke", "snapper", "snowfall", "socket", "solar", "solstice", "sonar", "sorrel", "sparrow", "spectra",
            "sphere", "spider", "spindle", "spiral", "spire", "spruce", "squash", "squirrel", "stable", "stamen",
            "starling", "steeple", "stellar", "stencil", "steppe", "sterling", "stew", "stone", "stork", "strata",
            "studio", "stylus", "sugar", "sulfur", "sumac", "summit", "sunbeam", "sundial", "sunset", "switch",
            "sycamore", "symbol", "tablet", "tackle", "taiga", "talon", "tamarind", "tandem", "tangerine", "tannin",
            "tapestry", "tarmac", "tarsier", "tartan", "teapot", "teasel", "tempest", "temple", "tenon", "terrace",
            "terrier", "thatch", "thimble", "thistle", "thrush", "thunder", "thyme", "tiger", "timber", "tinsel",
            "toadstool", "topaz", "torch", "torrent", "tortoise", "totem", "toucan", "tower", "tractor", "trail",
            "trapeze", "trawler", "trellis", "tremor", "trench", "trident", "trillium", "trinket", "triode", "tripod",
            "trolley", "tropic", "trout", "truffle", "trumpet", "tundra", "tunnel", "turban", "turbine", "turmeric",
            "turnip", "turquoise", "turtle", "tusk", "tuxedo", "twilight", "twine", "typhoon", "umber", "umbrella",
            "unicorn", "unison", "upland", "uranium", "urchin", "utensil", "valley", "valve", "vanilla", "vector",
            "velvet", "veranda", "verbena", "verdant", "vertex", "vessel", "viaduct", "vibrant", "village", "vinegar",
            "violet", "violin", "viper", "vortex", "voyage", "waffle", "wagon", "wallaby", "walnut", "walrus",
            "warbler", "warden", "wasabi", "wasp", "waterfall", "wattage", "wattle", "weasel", "weather", "weaver",
            "wedge", "weir", "wharf", "wheat", "whippet", "whirl", "whisper", "whistle", "wicker", "widgeon",
            "willow", "windmill", "window", "winter", "wisteria", "wizard", "wombat", "woodland", "wren", "yarrow",
            "yew", "yonder", "yucca", "zenith", "zephyr", "zinc", "zinnia", "zircon", "zodiac", "zulu",
        )
    }
}

class TextRedactorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "text-redactor",
        title = "Text Redactor",
        subtitle = "Mask emails, phones, payment cards, IP addresses, and custom keywords",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isSensitive = true,
        isFeatured = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("regex-tester", "text-cleaner"),
        keywords = persistentListOf("redact", "pii", "mask", "email", "phone", "credit card"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("emails", "Redact Emails", true),
            ToolOptionSpec.Toggle("phones", "Redact Phone Numbers", true),
            ToolOptionSpec.Toggle("cards", "Redact Card Numbers (Luhn)", true),
            ToolOptionSpec.Toggle("ips", "Redact IPv4 Addresses", true),
            ToolOptionSpec.TextField("customTerms", "Custom Terms (comma-separated)", placeholder = "e.g. secret, ACME Corp"),
            ToolOptionSpec.Choice(
                key = "style",
                label = "Mask Style",
                defaultKey = "tag",
                choices = listOf(
                    ChoiceItem("tag", "[REDACTED]"),
                    ChoiceItem("blocks", "████████"),
                ),
            ),
        ),
    )

    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val phoneRegex = Regex("""(?<!\d)(?:\+?\d{1,3}[\s.-]?)?(?:\(\d{2,4}\)|\d{2,4})[\s.-]?\d{3,4}[\s.-]?\d{3,4}(?!\d)""")
    private val cardCandidateRegex = Regex("""\b(?:\d[ -]*?){13,19}\b""")
    private val aadhaarPanRegex = Regex("""\b\d{4}[\s-]?\d{4}[\s-]?\d{4}\b|\b[A-Z]{5}\d{4}[A-Z]\b""")
    private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\.){3}(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\b""")

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        var text = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val maskBlock = opts["style"] == "blocks"
        var redactions = 0

        if (opts["emails"] != "false") {
            text = emailRegex.replace(text) { m ->
                redactions++
                if (maskBlock) "█".repeat(m.value.length.coerceAtMost(16)) else "[EMAIL_REDACTED]"
            }
        }
        if (opts["cards"] != "false") {
            text = cardCandidateRegex.replace(text) { m ->
                val digits = m.value.filter { it.isDigit() }
                if (digits.length in 13..19 && passesLuhn(digits)) {
                    redactions++
                    if (maskBlock) "█".repeat(16) else "[CARD_REDACTED]"
                } else {
                    m.value
                }
            }
            text = aadhaarPanRegex.replace(text) { m ->
                redactions++
                if (maskBlock) "█".repeat(m.value.length.coerceIn(8, 14)) else "[GOV_ID_REDACTED]"
            }
        }
        if (opts["ips"] != "false") {
            text = ipv4Regex.replace(text) {
                redactions++
                if (maskBlock) "██████████" else "[IP_REDACTED]"
            }
        }
        if (opts["phones"] != "false") {
            text = phoneRegex.replace(text) { m ->
                val digits = m.value.count { it.isDigit() }
                if (digits in 7..15) {
                    redactions++
                    if (maskBlock) "█".repeat(m.value.length.coerceAtMost(14)) else "[PHONE_REDACTED]"
                } else {
                    m.value
                }
            }
        }

        val customTerms = opts["customTerms"].orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        for (term in customTerms) {
            val pattern = Regex(Regex.escape(term), RegexOption.IGNORE_CASE)
            text = pattern.replace(text) {
                redactions++
                if (maskBlock) "█".repeat(term.length.coerceIn(4, 16)) else "[REDACTED]"
            }
        }

        return successText(
            text = text,
            format = "REDACTED",
            metrics = listOf(MetricItem("Redactions", redactions.toString())),
        )
    }

    private fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}
