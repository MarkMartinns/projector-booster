package com.local.projectorboost;

import java.util.Locale;

public class EqPreset {
    public static final String ID_FLAT = "flat";
    public static final String ID_CINEMA = "cinema";
    public static final String ID_BASS = "bass";
    public static final String ID_VOCAL = "vocal";
    public static final String ID_ROCK = "rock";
    public static final String ID_POP = "pop";
    public static final String ID_ELECTRONIC = "electronic";
    public static final String ID_NIGHT = "night";
    public static final String ID_CUSTOM = "custom";

    // Reference anchor frequencies (Hz) used to interpolate smoothly for any device band layout
    private static final double[] ANCHOR_FREQS_HZ = new double[]{60.0, 230.0, 910.0, 3600.0, 14000.0};

    public final String id;
    public final String label;
    public final int[] anchorLevelsMb; // 5 values matching ANCHOR_FREQS_HZ
    public final int bassStrength;     // 0..1000
    public final int virtStrength;     // 0..1000

    public EqPreset(String id, String label, int[] anchorLevelsMb, int bassStrength, int virtStrength) {
        this.id = id;
        this.label = label;
        this.anchorLevelsMb = anchorLevelsMb;
        this.bassStrength = bassStrength;
        this.virtStrength = virtStrength;
    }

    public static final EqPreset[] BUILT_IN = new EqPreset[]{
            new EqPreset(ID_FLAT, "Plano", new int[]{0, 0, 0, 0, 0}, 0, 0),
            new EqPreset(ID_CINEMA, "Cinema", new int[]{550, 250, 300, 450, 550}, 450, 350),
            new EqPreset(ID_BASS, "Graves+", new int[]{1100, 700, 100, 150, 250}, 800, 150),
            new EqPreset(ID_VOCAL, "Voz", new int[]{-350, 50, 700, 800, 250}, 0, 100),
            new EqPreset(ID_ROCK, "Rock", new int[]{700, 300, -150, 450, 750}, 400, 200),
            new EqPreset(ID_POP, "Pop", new int[]{-100, 350, 550, 400, -100}, 250, 200),
            new EqPreset(ID_ELECTRONIC, "Eletrônica", new int[]{850, 450, 0, 350, 700}, 650, 300),
            new EqPreset(ID_NIGHT, "Noturno", new int[]{-550, -150, 500, 600, 150}, 0, 0)
    };

    public static EqPreset findById(String id) {
        if (id == null) return null;
        for (EqPreset p : BUILT_IN) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public static String labelForId(String id) {
        if (ID_CUSTOM.equals(id)) return "Personalizado";
        EqPreset p = findById(id);
        return p != null ? p.label : "Personalizado";
    }

    /**
     * Interpolates this preset's curve in log-frequency space to fit any device's actual equalizer bands.
     */
    public short[] computeBandLevels(int[] centerFreqsHz, short minMb, short maxMb) {
        int n = centerFreqsHz.length;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double f = Math.max(20.0, centerFreqsHz[i]);
            double valMb = interpolateMb(f);
            int clamped = (int) Math.round(Math.max(minMb, Math.min(maxMb, valMb)));
            out[i] = (short) clamped;
        }
        return out;
    }

    private double interpolateMb(double freqHz) {
        if (freqHz <= ANCHOR_FREQS_HZ[0]) return anchorLevelsMb[0];
        int last = ANCHOR_FREQS_HZ.length - 1;
        if (freqHz >= ANCHOR_FREQS_HZ[last]) return anchorLevelsMb[last];

        double logF = Math.log(freqHz);
        for (int i = 0; i < last; i++) {
            if (freqHz >= ANCHOR_FREQS_HZ[i] && freqHz <= ANCHOR_FREQS_HZ[i + 1]) {
                double log0 = Math.log(ANCHOR_FREQS_HZ[i]);
                double log1 = Math.log(ANCHOR_FREQS_HZ[i + 1]);
                double t = (logF - log0) / (log1 - log0);
                return anchorLevelsMb[i] + t * (anchorLevelsMb[i + 1] - anchorLevelsMb[i]);
            }
        }
        return 0.0;
    }

    public static String formatFreq(int hz) {
        if (hz >= 1000) {
            if (hz % 1000 == 0) {
                return (hz / 1000) + " kHz";
            }
            return String.format(Locale.US, "%.1f kHz", hz / 1000.0f);
        }
        return hz + " Hz";
    }

    public static String formatFreqShort(int hz) {
        if (hz >= 1000) {
            if (hz % 1000 == 0) {
                return (hz / 1000) + "k";
            }
            return String.format(Locale.US, "%.1fk", hz / 1000.0f);
        }
        return hz + "Hz";
    }
}
