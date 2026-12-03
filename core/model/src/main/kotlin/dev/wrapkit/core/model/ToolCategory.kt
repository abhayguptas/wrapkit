package dev.wrapkit.core.model

import kotlinx.serialization.Serializable

/**
 * All 12 canonical utility categories across the WrapKit catalog.
 */
@Serializable
enum class ToolCategory(
    val id: String,
    val title: String,
    val accentHex: Long,
    val description: String,
) {
    IMAGES("images", "Images", 0xFF4D6FFF, "Compress, resize, convert, and scrub EXIF locally"),
    PDF("pdf", "PDF", 0xFFFF6B5E, "Merge, split, and build PDFs directly on device"),
    DATA("data", "Data", 0xFFA6E22E, "Inspect, filter, and clean CSV and structured datasets"),
    DEVELOPER("developer", "Developer", 0xFFB8A7FF, "Format, validate, hash, encode, and test regexes"),
    TEXT("text", "Text", 0xFFFFD84D, "Analyze, transform, clean, and preview text and Markdown"),
    DESIGN("design", "Design", 0xFFFF8FC7, "Colors, contrast, palettes, CSS, and sanitized SVG"),
    FILES("files", "Files", 0xFF5CE1A3, "Inspect file signatures, hashes, hex bytes, and archives"),
    UTILITIES("utilities", "Utilities", 0xFFFF9F43, "Unit converters, calculators, and offline QR tools"),
    BUSINESS("business", "Business", 0xFFD4A373, "Precision financial math, invoices, and margins"),
    SOCIAL("social", "Social", 0xFFFF5C93, "Social image templates, counters, and text formatters"),
    SECURITY("security", "Security", 0xFF46D4E6, "Passwords, passphrases, redaction, and local crypto"),
    MEDIA("media", "Media", 0xFFE35BFF, "Audio and video inspection, trimming, and DSP"),
}

@Serializable
enum class WrapKitFileType(val label: String, val mimePrefixes: List<String>) {
    IMAGE("IMAGE", listOf("image/")),
    PDF("PDF", listOf("application/pdf")),
    CSV("CSV", listOf("text/csv", "text/tab-separated-values")),
    JSON("JSON", listOf("application/json", "text/json")),
    XML("XML", listOf("application/xml", "text/xml")),
    YAML("YAML", listOf("application/yaml", "text/yaml", "application/x-yaml")),
    MARKDOWN("MD", listOf("text/markdown")),
    SVG("SVG", listOf("image/svg+xml")),
    ZIP("ZIP", listOf("application/zip", "application/x-zip-compressed")),
    TEXT("TEXT", listOf("text/plain")),
    AUDIO("AUDIO", listOf("audio/")),
    VIDEO("VIDEO", listOf("video/")),
    FONT("FONT", listOf("font/")),
    BINARY("FILE", listOf("application/octet-stream")),
}

@Serializable
enum class WorkspaceArchetype {
    TRANSFORM_STUDIO,
    DIFF_INSPECTOR,
    CALCULATOR_DOCUMENT,
    VISUAL_CANVAS,
    DOCUMENT_GRID,
    MEDIA_TIMELINE,
    CUSTOM_CSV_STUDIO,
    CUSTOM_QR_SCANNER,
}

@Serializable
enum class ThemeMode {
    LIGHT,
    DARK,
    AMOLED,
    SYSTEM,
}
