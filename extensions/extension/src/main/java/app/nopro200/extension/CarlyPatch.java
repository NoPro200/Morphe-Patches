package app.nopro200.extension;

/** Called from the patched license checks instead of the original implementation. */
public final class CarlyPatch {
    private CarlyPatch() {}

    public static boolean isPremium() {
        return true;
    }
}
