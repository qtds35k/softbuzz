package com.qtds35k.softbuzz;

import android.content.Context;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** The styles an app can be given, the tick each one plays, and the silent hold. */
final class Ticker {
    private Ticker() {}

    static final int KEEP = 0, MUTE = 1, TINY = 2, LIGHT = 3, CLEAR = 4, DOUBLE = 5;
    static final String[] STYLE_NAMES = {"原樣（不處理）", "不震", "極輕一下", "輕一下", "清楚一下", "輕輕兩下"};

    /** Same importance as the app's own buzz, so our repeating effect wins the tie. */
    private static final VibrationAttributes NOTIFICATION =
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION);

    /** A second of nothing. Repeated, it holds the vibrator until release(). */
    private static final VibrationEffect SILENCE =
            VibrationEffect.createWaveform(new long[] {1000}, new int[] {0}, -1);

    private static final int TICK = VibrationEffect.Composition.PRIMITIVE_TICK;
    private static final int CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK;

    /** Just the tick: for trying a style out, or for an app that would not have buzzed. */
    static void tick(Context c, int style) {
        VibrationEffect tick = effect(c, style);
        if (tick != null) vibrator(c).vibrate(tick, NOTIFICATION);
    }

    /**
     * The style's tick, then silence until release(), as one repeating effect.
     * Being repeating, it also replaces a hold already running for another app.
     */
    static void tickThenHold(Context c, int style) {
        VibrationEffect tick = effect(c, style);
        vibrator(c).vibrate(tick == null
                ? VibrationEffect.createRepeatingEffect(SILENCE)
                : VibrationEffect.createRepeatingEffect(tick, SILENCE), NOTIFICATION);
    }

    /** Stops this app's vibration only; other apps' are not affected. */
    static void release(Context c) {
        vibrator(c).cancel();
    }

    /** Null for the styles that play nothing. */
    private static VibrationEffect effect(Context c, int style) {
        boolean primitives = vibrator(c).areAllPrimitivesSupported(TICK, CLICK);
        switch (style) {
            case TINY:   return primitives ? one(TICK, 1.0f) : step(15);
            case LIGHT:  return primitives ? one(CLICK, 0.6f) : step(25);
            case CLEAR:  return primitives ? one(CLICK, 1.0f) : step(40);
            case DOUBLE: return primitives
                    ? VibrationEffect.startComposition()
                            .addPrimitive(CLICK, 0.6f)
                            .addPrimitive(CLICK, 0.6f, 80)
                            .compose()
                    : VibrationEffect.createWaveform(new long[] {25, 80, 25}, new int[] {255, 0, 255}, -1);
            default:     return null;
        }
    }

    private static VibrationEffect one(int primitive, float scale) {
        return VibrationEffect.startComposition().addPrimitive(primitive, scale).compose();
    }

    /** For a motor without haptic primitives: a plain short step. */
    private static VibrationEffect step(long ms) {
        return VibrationEffect.createOneShot(ms, 255);
    }

    private static Vibrator vibrator(Context c) {
        return c.getSystemService(Vibrator.class);
    }
}
