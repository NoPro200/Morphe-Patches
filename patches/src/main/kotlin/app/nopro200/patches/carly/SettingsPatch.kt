package app.nopro200.patches.carly

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.addMethod
import app.morphe.patches.all.misc.resources.addAppResources
import app.morphe.patches.all.misc.resources.addResourcesPatch
import app.morphe.patches.all.misc.resources.localesDefault
import app.morphe.patches.all.misc.resources.setAddResourceLocale
import app.morphe.patches.shared.misc.settings.preference.BasePreference
import app.morphe.patches.shared.misc.settings.preference.BasePreferenceScreen
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import app.morphe.patches.shared.misc.settings.settingsPatch
import app.morphe.util.ResourceGroup
import app.morphe.util.copyResources
import app.nopro200.patches.shared.COMPATIBILITY_CARLY

private const val EXTENSION_CLASS = "Lapp/nopro200/extension/settings/CarlyActivityHook;"

private val preferences = mutableSetOf<BasePreference>()

/**
 * The app ships {@code com.google.android.gms.common.api.GoogleApiActivity} but does not use it
 * for its own settings. The Morphe settings reuse it, so no new activity has to be declared,
 * which would fail for root installations.
 */
internal object GoogleApiActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/gms/common/api/GoogleApiActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val settingsResourcePatch = patch {
    dependsOn(
        settingsPatch(
            preferences = preferences,
        )
    )

    execute {
        // Only the default locale is bundled, so no translated strings are loaded.
        setAddResourceLocale(localesDefault)
        addAppResources("shared")

        copyResources(
            "settings",
            ResourceGroup(
                "drawable",
                "morphe_settings_icon_dynamic.xml",
                "morphe_settings_icon_light.xml",
                "morphe_settings_icon_bold_light.xml",
                "morphe_settings_icon_dark.xml",
                "morphe_settings_icon_bold_dark.xml",
                "morphe_settings_screen_about.xml",
                "morphe_settings_screen_about_bold.xml",
                "morphe_settings_screen_morphe.xml",
                "morphe_settings_screen_morphe_bold.xml",
            ),
            ResourceGroup("xml", "morphe_prefs.xml"),
            ResourceGroup("values", "attrs.xml"),
            ResourceGroup(
                "layout",
                "morphe_preference_with_icon.xml",
                "morphe_settings_with_toolbar.xml",
            ),
            ResourceGroup("drawable", "morphe_ic_dialog_alert.xml"),
        )
    }
}

@Suppress("unused")
val carlySettingsPatch = patch(
    name = "Settings",
    description = "Adds the Morphe settings, reachable from the app.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_CARLY)

    dependsOn(settingsResourcePatch, addResourcesPatch)

    execute {
        // Reuse GoogleApiActivity as the settings host.
        GoogleApiActivityOnCreateFingerprint.let {
            val classDef = it.classDef
            val method = it.method

            method.addInstructions(
                0,
                """
                    invoke-super { p0, p1 }, ${classDef.superclass}->onCreate(Landroid/os/Bundle;)V
                    invoke-static { p0 }, $EXTENSION_CLASS->initialize(Landroid/app/Activity;)V
                    return-void
                """,
            )

            classDef.addMethod(
                name = "onBackPressed",
                smali = """
                    invoke-static { p0 }, $EXTENSION_CLASS->handleBackPress(Landroid/app/Activity;)Z
                    move-result v0
                    if-nez v0, :handled
                    invoke-virtual { p0 }, Landroid/app/Activity;->finish()V
                    :handled
                    return-void
                """,
            )
        }
    }

    finalize {
        PreferenceScreen.close()
    }
}

/**
 * Screens and preferences of the Morphe settings.
 */
object PreferenceScreen : BasePreferenceScreen(rootScreenLayout = "@layout/morphe_preference_with_icon") {
    private val APP = Group("morphe_settings_group_app")

    /**
     * The root screen, shown first.
     */
    val MAIN = rootScreen(key = "morphe_main_screen", icon = "morphe", group = APP)

    init {
        // The shared settings the extension's settings screen exposes.
        MAIN.addPreferences(
            SwitchPreference("morphe_show_menu_icons"),
        )
    }

    override fun commit(preference: BasePreference) {
        preferences += preference
    }
}
