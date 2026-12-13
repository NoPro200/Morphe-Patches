package app.nopro200.extension.airconsole;

import static java.lang.Boolean.TRUE;

import app.morphe.extension.shared.settings.BaseSettings;
import app.morphe.extension.shared.settings.BooleanSetting;

/**
 * Settings of the AirConsole patches.
 */
public class AirConsoleSettings extends BaseSettings {
    /** Report the device as Hero to the game console. */
    public static final BooleanSetting UNLOCK_PREMIUM =
            new BooleanSetting("morphe_airconsole_unlock_premium", TRUE, true);

    /** Make the controller pages black. */
    public static final BooleanSetting AMOLED =
            new BooleanSetting("morphe_airconsole_amoled", TRUE, true);
}
