package app.nopro200.patches.airconsole

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.smali.ExternalLabel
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
import app.nopro200.patches.shared.COMPATIBILITY_AIRCONSOLE
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.util.MethodUtil

internal const val EXTENSION_CLASS = "Lapp/nopro200/extension/airconsole/AirConsoleWebViewHook;"
private const val BASE_ACTIVITY_HOOK_CLASS = "Lapp/morphe/extension/shared/settings/BaseActivityHook;"
private const val ACTIVITY_HOOK_CLASS = "Lapp/nopro200/extension/airconsole/AirConsoleActivityHook;"

private const val GOOGLE_API_ACTIVITY = "com.google.android.gms.common.api.GoogleApiActivity"
private const val SETTINGS_ALIAS = "app.nopro200.extension.airconsole.SettingsAlias"

private val preferences = mutableSetOf<BasePreference>()

/**
 * The Cordova WebView client. Its `shouldInterceptRequest` is the only place where every request
 * of both the shell page and the platform iframe passes through.
 */
object SystemWebViewClientRequestFingerprint : Fingerprint(
    definingClass = "Lorg/apache/cordova/engine/SystemWebViewClient;",
    name = "shouldInterceptRequest",
    returnType = "Landroid/webkit/WebResourceResponse;",
    parameters = listOf("Landroid/webkit/WebView;", "Landroid/webkit/WebResourceRequest;"),
)

/**
 * The app ships `GoogleApiActivity` but never uses it, so the Morphe settings reuse it.
 */
internal object GoogleApiActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/gms/common/api/GoogleApiActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

/**
 * Injects the extension into the request handler. The functional registers are allocated by the
 * patcher, because the method only has the three parameter registers.
 */
internal fun injectInterception(fingerprint: Fingerprint) {
    val method = fingerprint.method
    val original = method.implementation?.instructions?.first()
        ?: throw PatchException("shouldInterceptRequest has no implementation")

    method.addInstructions(
        0,
        """
            invoke-static { p1, p2 }, $EXTENSION_CLASS->shouldInterceptRequest(Landroid/webkit/WebView;Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;
            move-result-object t0
            if-eqz t0, :airconsole_original
            return-object t0
        """,
        ExternalLabel("airconsole_original", original),
    )
}

private val settingsResourcePatch = patch {
    dependsOn(
        settingsPatch(
            preferences = preferences,
        )
    )

    execute {
        setAddResourceLocale(localesDefault)
        addAppResources("airconsole")

        copyResources(
            "settings",
            ResourceGroup(
                "drawable",
                "morphe_settings_icon_dynamic.xml",
                "morphe_settings_icon_light.xml",
                "morphe_settings_icon_bold_light.xml",
                "morphe_settings_icon_dark.xml",
                "morphe_settings_icon_bold_dark.xml",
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
val airConsoleSettingsPatch = patch(
    name = "Settings",
    description = "Adds the Morphe settings, reachable from the app.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_AIRCONSOLE)

    dependsOn(settingsResourcePatch, addResourcesPatch)

    execute {
        // Same host trick as the Carly settings: onCreate is replaced by the extension call, and
        // the class's own methods are dropped because the original flow no longer runs.
        GoogleApiActivityOnCreateFingerprint.let {
            val classDef = it.classDef
            val method = it.method

            method.addInstructions(
                0,
                """
                    invoke-super { p0, p1 }, ${classDef.superclass}->onCreate(Landroid/os/Bundle;)V
                    invoke-static { p0 }, $ACTIVITY_HOOK_CLASS->initialize(Landroid/app/Activity;)V
                    return-void
                """,
            )

            classDef.methods.removeIf { m -> m != method && !MethodUtil.isConstructor(m) }

            classDef.addMethod(
                name = "attachBaseContext",
                accessFlags = listOf(AccessFlags.PROTECTED),
                parameters = listOf("Landroid/content/Context;"),
                smali = """
                    invoke-static { p1 }, $BASE_ACTIVITY_HOOK_CLASS->getAttachBaseContext(Landroid/content/Context;)Landroid/content/Context;
                    move-result-object p1
                    invoke-super { p0, p1 }, ${classDef.superclass}->attachBaseContext(Landroid/content/Context;)V
                    return-void
                """,
            )

            classDef.addMethod(
                name = "onBackPressed",
                smali = """
                    invoke-static { p0 }, $ACTIVITY_HOOK_CLASS->handleBackPress(Landroid/app/Activity;)Z
                    move-result v0
                    if-nez v0, :handled
                    invoke-virtual { p0 }, Landroid/app/Activity;->finish()V
                    :handled
                    return-void
                """,
            )
        }

        resourceXml("AndroidManifest.xml").use { manifest ->
            val application = manifest.elements("application").first()

            val activity = application.elements("activity").firstOrNull {
                it.attribute("android:name") == GOOGLE_API_ACTIVITY
            } ?: return@use

            activity.setAttribute("android:exported", "true")
            activity.appendChild("intent-filter") {
                setAttribute("android:priority", "999")
                appendChild("action") { setAttribute("android:name", "android.intent.action.MAIN") }
                appendChild("category") { setAttribute("android:name", "android.intent.category.DEFAULT") }
                appendChild("data") { setAttribute("android:scheme", "morphe_settings_intent") }
            }

            application.appendChild("activity-alias") {
                setAttribute("android:name", SETTINGS_ALIAS)
                setAttribute("android:targetActivity", GOOGLE_API_ACTIVITY)
                setAttribute("android:exported", "true")
                setAttribute("android:label", "AirConsole Morphe settings")
                setAttribute("android:icon", "@mipmap/ic_launcher")
                appendChild("intent-filter") {
                    appendChild("action") { setAttribute("android:name", "android.intent.action.MAIN") }
                    appendChild("category") { setAttribute("android:name", "android.intent.category.LAUNCHER") }
                }
            }
        }
    }

    finalize {
        PreferenceScreen.close()

        // The shared settings layout uses the old support library Toolbar, which this app does
        // not ship. It uses androidx, so the tag is renamed to the androidx class.
        resourceXml("res/layout/morphe_settings_with_toolbar.xml").use { layout ->
            fun rename(element: app.morphe.patcher.xml.XmlElement) {
                if (element.tag == "android.support.v7.widget.Toolbar") {
                    element.tag = "androidx.appcompat.widget.Toolbar"
                }
                element.children.forEach(::rename)
            }
            rename(layout.root)
        }
    }
}

/**
 * Screens and preferences of the Morphe settings.
 */
object PreferenceScreen : BasePreferenceScreen(rootScreenLayout = "@layout/morphe_preference_with_icon") {
    private val GENERAL = Group("morphe_settings_group_general")

    val MAIN = rootScreen(key = "morphe_main_screen", icon = "morphe", group = GENERAL)

    init {
        MAIN.addPreferences(
            SwitchPreference("morphe_airconsole_unlock_premium", summary = true),
            SwitchPreference("morphe_airconsole_amoled", summary = true),
        )
    }

    override fun commit(preference: BasePreference) {
        preferences += preference
    }
}
