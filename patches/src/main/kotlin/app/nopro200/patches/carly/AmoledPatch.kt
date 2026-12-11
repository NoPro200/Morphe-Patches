package app.nopro200.patches.carly

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.patch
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
    }
}
