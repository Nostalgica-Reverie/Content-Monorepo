package net.nostalgica.reveritas.tweaks;

/** The colors of the two standard lights never change, so they are only sent again when something else may have changed them. */
public final class Lights {
    public static boolean colorsSent;
    /** True while the game sets its standard lights. */
    public static boolean standard;

    private Lights() {
    }
}
