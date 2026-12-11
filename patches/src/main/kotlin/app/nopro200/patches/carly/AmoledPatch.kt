package app.nopro200.patches.carly

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.morphe.patches.all.misc.resources.addAppResources
import app.morphe.patches.all.misc.resources.addResourcesPatch
import app.morphe.patches.all.misc.resources.localesDefault
import app.morphe.patches.all.misc.resources.setAddResourceLocale
import app.morphe.patcher.xml.ResourceXml
import app.morphe.patcher.xml.XmlElement
import app.nopro200.patches.shared.COMPATIBILITY_CARLY

/**
 * Compose packs a colour into a long as `colorSpaceId << 32 | argb`. The colour space id of sRGB is
 * 0, so an opaque colour is just `0x00000000` followed by its ARGB value.
 */
private const val BLACK = 0xFF00000000000000UL
private const val NEAR_BLACK = 0xFF0A0A0A00000000UL
private const val SURFACE_BLACK = 0xFF0D0D0D00000000UL
private const val SEPARATOR_BLACK = 0xFF2A2A2A00000000UL

/**
 * The app is dark already, but its surfaces are navy and grey rather than black. These getters are
 * only used for backgrounds (gradients, scaffolds, text fields, switches, separators); the text
 * colours (`CarlyFont*`, `CarlyGrey20`) are left alone so nothing becomes unreadable.
 */
private val AMOLED_COLOURS = mapOf(
    CarlyBackgroundDarkFingerprint to BLACK,
    CarlyBackgroundGreyLightFingerprint to NEAR_BLACK,
    CarlyBackgroundLightFingerprint to SURFACE_BLACK,
    CarlyGrey85Fingerprint to BLACK,
    CarlyGrey50Fingerprint to BLACK,
    CarlyGrey80Fingerprint to BLACK,
    CarlySeparatorBackgroundFingerprint to SEPARATOR_BLACK,
)

/**
 * Most of the app is XML/DataBinding, and many of its drawables hardcode the navy palette as hex
 * literals instead of pointing at the colour resources. The page backgrounds, the bottom navigation
 * gradient and the icon tiles are all drawables like this, so they have to be rewritten as well.
 *
 * Only the background tones are mapped. The text/steel and border tones (`#ff99a3b5`, `#ffacb5c5`,
 * `#ff535966`, `#ff494d57`) and the accents stay, so nothing becomes unreadable. Values are matched
 * with any alpha, so `#ff...` and a translucent variant of the same RGB are both caught.
 */
private val NAVY_TO_BLACK = mapOf(
    "131720" to "000000", // carlyBackgroundDark
    "363c4c" to "0d0d0d", // carlyBackgroundLight
    "3e434e" to "000000", // carlyGrey50
    "343942" to "0a0a0a", // carlyGrey60
    "2e3138" to "050505", // carlyGrey70
    "24272c" to "000000", // carlyGrey80
    "1d1f23" to "000000", // carlyGrey85
    "1a1c1f" to "000000", // carlyGrey90
    "202631" to "0a0a0a", // carlyButtonPassive
    "23262b" to "0a0a0a", // gradient top of background_universal / bottom_navigation_bg
    // Off-palette navy tones baked into individual drawables (card fills, icon details,
    // dialog gradients). None has a matching resource, but they are all dark surfaces.
    "374150" to "000000",
    "353c4d" to "0d0d0d",
    "39414f" to "000000",
    "14171f" to "000000",
    "15171d" to "000000",
    "14161c" to "000000",
    "20242d" to "050505",
    "22252f" to "050505",
    "333a42" to "0d0d0d",
    "292d33" to "050505",
    "0d0700" to "000000",
    "191919" to "000000",
)

/**
 * Rewrites a navy literal to its black equivalent, keeping the alpha of a translucent value.
 * Returns null when the value is not a colour or is not part of the navy palette.
 */
private fun remapNavyColour(value: String?): String? {
    if (value == null || !value.startsWith("#")) return null
    val hex = value.substring(1).lowercase()
    val (alpha, rgb) = when (hex.length) {
        8 -> hex.substring(0, 2) to hex.substring(2) // AARRGGBB
        6 -> "ff" to hex // RRGGBB, treat as opaque
        else -> return null
    }
    val mapped = NAVY_TO_BLACK[rgb] ?: return null
    return "#$alpha$mapped"
}

/** Walks every element and rewrites the fill/stroke/gradient/solid colours that are navy. */
private fun ResourceXml.remapNavyColours() {
    fun walk(element: XmlElement) {
        element.attributeNames.forEach { name ->
            val remapped = remapNavyColour(element.attribute(name))
            if (remapped != null) element.setAttribute(name, remapped)
        }
        element.children.forEach(::walk)
    }
    walk(root)
}

/**
 * The connect button and the feature cards are palette PNGs (nine-patch backgrounds), which no XML
 * rewrite reaches. Their navy is in the palette. Rewrite every dark, bluish palette entry to a
 * darker grey of the same luminance; light icon strokes and the orange accent stay. The pixel data
 * and alpha are untouched, only the colour table and its CRC change.
 *
 * Only files that are known to be flat navy backgrounds are listed, so photos are left alone.
 */
private val NAVY_BACKGROUND_PNGS = listOf(
    "connection_bg_base",
    "connection_bg_passive",
    "connection_bg_active",
    "feature_card_border_bg",
    "feature_card_border_small_bg",
    "carly_universal_adapter_bg",
    "carly_other_adapter_bg",
    "health_unknown_button_bg",
    "ic_overall_health_score_icon_bg",
)

private fun neutraliseNavyPng(bytes: ByteArray): ByteArray {
    // colortype lives in the IHDR at byte 25. 3 = palette, 6 = RGBA.
    val colorType = if (bytes.size > 25) bytes[25].toInt() and 0xFF else -1
    if (colorType == 6) return neutraliseRgba(bytes)
    if (colorType != 3) return bytes

    // A palette PNG stores its colour table as an uncompressed "PLTE" chunk; walk the chunks.
    var offset = 8 // signature
    while (offset + 12 <= bytes.size) {
        val length = ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
        val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
        val dataStart = offset + 8
        val dataEnd = dataStart + length
        if (dataEnd + 4 > bytes.size) break

        if (type == "PLTE") {
            var changed = false
            var i = dataStart
            while (i + 2 < dataEnd) {
                val r = bytes[i].toInt() and 0xFF
                val g = bytes[i + 1].toInt() and 0xFF
                val b = bytes[i + 2].toInt() and 0xFF
                val luminance = (r * 0.299 + g * 0.587 + b * 0.114)
                // Dark and even slightly bluish: neutralise to a darker grey of the same luminance.
                if (luminance < 120 && b > r) {
                    val grey = (luminance * 0.45).toInt().coerceIn(0, 255)
                    bytes[i] = grey.toByte()
                    bytes[i + 1] = grey.toByte()
                    bytes[i + 2] = grey.toByte()
                    changed = true
                }
                i += 3
            }
            if (changed) updateCrc(bytes, offset, length)
        }
        if (type == "IEND") break
        offset = dataEnd + 4
    }
    return bytes
}

/**
 * RGBA PNGs (the adapter cards) have no palette, so the pixels themselves are neutralised: every
 * dark, bluish pixel becomes a darker grey of the same luminance. The image is re-encoded, which is
 * fine because these are flat backgrounds without nine-patch markers.
 */
private fun neutraliseRgba(bytes: ByteArray): ByteArray {
    val source = javax.imageio.ImageIO.read(bytes.inputStream())
    var changed = false
    for (y in 0 until source.height) {
        for (x in 0 until source.width) {
            val argb = source.getRGB(x, y)
            val a = (argb ushr 24) and 0xFF
            if (a == 0) continue
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val luminance = r * 0.299 + g * 0.587 + b * 0.114
            if (luminance < 120 && b > r) {
                val grey = (luminance * 0.45).toInt().coerceIn(0, 255)
                source.setRGB(x, y, (a shl 24) or (grey shl 16) or (grey shl 8) or grey)
                changed = true
            }
        }
    }
    if (!changed) return bytes
    val out = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.write(source, "png", out)
    return out.toByteArray()
}

private fun updateCrc(bytes: ByteArray, offset: Int, length: Int) {
    val crc = java.util.zip.CRC32()
    crc.update(bytes, offset + 4, 4 + length)
    val value = crc.value.toInt()
    val crcAt = offset + 8 + length
    bytes[crcAt] = (value ushr 24).toByte()
    bytes[crcAt + 1] = (value ushr 16).toByte()
    bytes[crcAt + 2] = (value ushr 8).toByte()
    bytes[crcAt + 3] = value.toByte()
}

@Suppress("unused")
val amoledPatch = patch(
    name = "AMOLED dark theme",
    description = "Turns the app's navy and grey backgrounds, gradients and input fields pure black so " +
        "they use less power on OLED screens. Text and accent colours stay as they are.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_CARLY)

    dependsOn(addResourcesPatch)

    execute {
        AMOLED_COLOURS.forEach { (fingerprint, colour) ->
            fingerprint.method.addInstructions(
                0,
                """
                    const-wide v0, 0x${colour.toString(16)}L
                    return-wide v0
                """,
            )
        }
    }

    finalize {
        // The colour getters cover the Compose screens and the colour resources cover the XML
        // screens that resolve their surfaces through the theme. The drawables below hardcode the
        // navy palette, which neither reaches, so they are rewritten in place. Drawables are
        // decoded on first use, so this belongs in the resource phase, not in execute.
        setAddResourceLocale(localesDefault)
        addAppResources("carly")

        listDecodableFiles("res/drawable*/*.xml").forEach { path ->
            resourceXml(path).use { drawable -> drawable.remapNavyColours() }
        }

        // A handful of layouts set a navy literal directly on a view instead of a drawable.
        listDecodableFiles("res/layout*/*.xml").forEach { path ->
            resourceXml(path).use { layout -> layout.remapNavyColours() }
        }

        // Colour state lists can carry their own literals (selection/tint colours).
        listDecodableFiles("res/color*/*.xml").forEach { path ->
            resourceXml(path).use { selector -> selector.remapNavyColours() }
        }

        // Nine-patch backgrounds are palette PNGs; neutralise the navy in their palette.
        NAVY_BACKGROUND_PNGS.forEach { name ->
            listDecodableFiles("res/drawable*/$name.png").forEach { path ->
                val file = resourceFile(path)
                file.writeBytes(neutraliseNavyPng(file.readBytes()))
            }
        }
    }
}
