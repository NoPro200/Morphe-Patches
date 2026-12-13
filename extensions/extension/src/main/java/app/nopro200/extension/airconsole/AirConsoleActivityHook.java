package app.nopro200.extension.airconsole;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.preference.PreferenceFragment;
import android.view.View;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.BaseActivityHook;
import app.morphe.extension.shared.settings.preference.AbstractPreferenceFragment;
import app.nopro200.extension.airconsole.settings.AirConsolePreferenceFragment;

/**
 * Hooks {@code com.google.android.gms.common.api.GoogleApiActivity}, which the app ships but does
 * not use, to show the Morphe settings instead.
 */
@SuppressWarnings({"unused", "deprecation"})
public class AirConsoleActivityHook extends BaseActivityHook {

    private static final String GOOGLE_API_ACTIVITY_CLASS =
            "com.google.android.gms.common.api.GoogleApiActivity";

    /**
     * Injection point.
     */
    public static void initialize(Activity parentActivity) {
        Utils.setIsDarkModeEnabled(true);

        Intent intent = parentActivity.getIntent();
        if (intent != null && !MORPHE_SETTINGS_INTENT.equals(intent.getDataString())) {
            intent.setData(Uri.parse(MORPHE_SETTINGS_INTENT));
        }

        BaseActivityHook.initialize(new AirConsoleActivityHook(), parentActivity);
    }

    public static void openSettings(Context context) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.setData(Uri.parse(MORPHE_SETTINGS_INTENT));
            intent.setClassName(context, GOOGLE_API_ACTIVITY_CLASS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ex) {
            Logger.printException(() -> "Failed to open Morphe settings", ex);
        }
    }

    /**
     * Injection point.
     *
     * @return if the original back press should be allowed to run.
     */
    public static boolean handleBackPress(Activity activity) {
        return AbstractPreferenceFragment.showRestartDialogIfNeeded(activity);
    }

    @Override
    protected void customizeActivityTheme(Activity activity) {
    }

    @Override
    protected int getToolbarBackgroundColor() {
        return 0xFF000000;
    }

    @Override
    protected Drawable getNavigationIcon() {
        return AirConsolePreferenceFragment.getBackButtonDrawable();
    }

    @Override
    protected View.OnClickListener getNavigationClickListener(Activity activity) {
        return view -> activity.finish();
    }

    @Override
    protected PreferenceFragment createPreferenceFragment() {
        return new AirConsolePreferenceFragment();
    }
}
