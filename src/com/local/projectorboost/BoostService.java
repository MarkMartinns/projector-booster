package com.local.projectorboost;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class BoostService extends Service {
    public static final String TAG = "ProjectorBoost";

    public static final String ACTION_SET_BOOST = "com.local.projectorboost.SET_BOOST";
    public static final String ACTION_SET_EQ = "com.local.projectorboost.SET_EQ";
    public static final String ACTION_SET_ALL = "com.local.projectorboost.SET_ALL";

    public static final String EXTRA_GAIN_MB = "gain_mb";
    public static final String EXTRA_ENABLED = "enabled";
    public static final String EXTRA_EQ_ENABLED = "eq_enabled";
    public static final String EXTRA_EQ_PRESET = "eq_preset";
    public static final String EXTRA_EQ_BANDS = "eq_bands";
    public static final String EXTRA_BASS_STRENGTH = "bass_strength";
    public static final String EXTRA_VIRT_STRENGTH = "virt_strength";

    public static final String PREFS = "boost_prefs";
    public static final String KEY_GAIN_MB = "gain_mb";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_EQ_ENABLED = "eq_enabled";
    public static final String KEY_EQ_PRESET = "eq_preset";
    public static final String KEY_EQ_BANDS = "eq_bands";
    public static final String KEY_BASS_STRENGTH = "bass_strength";
    public static final String KEY_VIRT_STRENGTH = "virt_strength";
    private static final String KEY_CACHED_FREQS = "cached_freqs_hz";
    private static final String KEY_CACHED_MIN_MB = "cached_min_mb";
    private static final String KEY_CACHED_MAX_MB = "cached_max_mb";
    private static final String KEY_CACHED_BASS_OK = "cached_bass_ok";
    private static final String KEY_CACHED_VIRT_OK = "cached_virt_ok";

    private static final String CHANNEL_ID = "boost_channel";
    private static final int NOTIF_ID = 1;
    private static final int[] DEFAULT_FREQS_HZ = new int[]{60, 230, 910, 3600, 14000};
    private static final short DEFAULT_MIN_MB = -1500;
    private static final short DEFAULT_MAX_MB = 1500;

    private static volatile BoostService activeInstance;
    private static volatile EqSpecs cachedSpecs;

    public static class EqSpecs {
        public final int[] centerFreqsHz;
        public final short minLevelMb;
        public final short maxLevelMb;
        public final boolean bassSupported;
        public final boolean virtSupported;

        public EqSpecs(int[] centerFreqsHz, short minLevelMb, short maxLevelMb,
                       boolean bassSupported, boolean virtSupported) {
            this.centerFreqsHz = centerFreqsHz;
            this.minLevelMb = minLevelMb;
            this.maxLevelMb = maxLevelMb;
            this.bassSupported = bassSupported;
            this.virtSupported = virtSupported;
        }

        public int getBandCount() {
            return centerFreqsHz.length;
        }
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private AudioManager audioManager;
    private AudioManager.AudioPlaybackCallback playbackCallback;
    private AudioDeviceCallback deviceCallback;
    private BroadcastReceiver audioSessionReceiver;
    private boolean receiversRegistered = false;

    private LoudnessEnhancer loudnessEnhancer;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    @SuppressWarnings("deprecation")
    private Virtualizer virtualizer;

    private boolean boostEnabled = false;
    private int gainMb = 0;
    private boolean eqEnabled = false;
    private String eqPresetId = EqPreset.ID_FLAT;
    private short[] eqBandsMb = new short[DEFAULT_FREQS_HZ.length];
    private int bassStrength = 0;
    private int virtStrength = 0;

    private long lastRecreateMs = 0L;
    private boolean suppressListenerReassert = false;

    private final Runnable reassertRunnable = () -> {
        if (!isAnythingActive()) return;
        Log.i(TAG, "Watchdog re-asserting global audio effects");
        reassertGlobalEffects(false);
    };

    private final Runnable routeReassertRunnable = () -> {
        if (!isAnythingActive()) return;
        Log.i(TAG, "Audio route changed — re-binding global audio effects");
        reassertGlobalEffects(true);
    };

    public static BoostService getInstance() {
        return activeInstance;
    }

    public static EqSpecs getEqSpecs(Context context) {
        if (cachedSpecs != null) return cachedSpecs;

        SharedPreferences sp = context.getSharedPreferences(PREFS, MODE_PRIVATE);
        int[] freqs = parseIntCsv(sp.getString(KEY_CACHED_FREQS, null));
        if (freqs != null && freqs.length >= 3) {
            short minMb = (short) sp.getInt(KEY_CACHED_MIN_MB, DEFAULT_MIN_MB);
            short maxMb = (short) sp.getInt(KEY_CACHED_MAX_MB, DEFAULT_MAX_MB);
            boolean bassOk = sp.getBoolean(KEY_CACHED_BASS_OK, true);
            boolean virtOk = sp.getBoolean(KEY_CACHED_VIRT_OK, true);
            cachedSpecs = new EqSpecs(freqs, minMb, maxMb, bassOk, virtOk);
            return cachedSpecs;
        }

        // Probe hardware specs safely without leaving any effect active
        EqSpecs probed = probeHardwareSpecs();
        cachedSpecs = probed;
        saveSpecsToPrefs(sp, probed);
        return probed;
    }

    private static EqSpecs probeHardwareSpecs() {
        int[] freqs = DEFAULT_FREQS_HZ;
        short minMb = DEFAULT_MIN_MB;
        short maxMb = DEFAULT_MAX_MB;
        boolean bassOk = false;
        boolean virtOk = false;

        Equalizer probeEq = null;
        try {
            probeEq = createGlobalEqualizer();
            if (probeEq != null) {
                short count = probeEq.getNumberOfBands();
                if (count >= 3 && count <= 16) {
                    freqs = new int[count];
                    for (short i = 0; i < count; i++) {
                        int mHz = probeEq.getCenterFreq(i);
                        freqs[i] = Math.max(20, mHz / 1000);
                    }
                }
                short[] range = probeEq.getBandLevelRange();
                if (range != null && range.length >= 2 && range[1] > range[0]) {
                    minMb = range[0];
                    maxMb = range[1];
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Equalizer probe fallback to defaults", t);
        } finally {
            if (probeEq != null) {
                try {
                    probeEq.release();
                } catch (Throwable ignored) {}
            }
        }

        BassBoost probeBass = null;
        try {
            probeBass = createGlobalBassBoost();
            bassOk = probeBass != null && probeBass.getStrengthSupported();
        } catch (Throwable t) {
            Log.w(TAG, "BassBoost not supported on this device", t);
        } finally {
            if (probeBass != null) {
                try {
                    probeBass.release();
                } catch (Throwable ignored) {}
            }
        }

        @SuppressWarnings("deprecation")
        Virtualizer probeVirt = null;
        try {
            probeVirt = createGlobalVirtualizer();
            virtOk = probeVirt != null && probeVirt.getStrengthSupported();
        } catch (Throwable t) {
            Log.w(TAG, "Virtualizer not supported on this device", t);
        } finally {
            if (probeVirt != null) {
                try {
                    probeVirt.release();
                } catch (Throwable ignored) {}
            }
        }

        return new EqSpecs(freqs, minMb, maxMb, bassOk, virtOk);
    }

    private static void saveSpecsToPrefs(SharedPreferences sp, EqSpecs specs) {
        sp.edit()
                .putString(KEY_CACHED_FREQS, toIntCsv(specs.centerFreqsHz))
                .putInt(KEY_CACHED_MIN_MB, specs.minLevelMb)
                .putInt(KEY_CACHED_MAX_MB, specs.maxLevelMb)
                .putBoolean(KEY_CACHED_BASS_OK, specs.bassSupported)
                .putBoolean(KEY_CACHED_VIRT_OK, specs.virtSupported)
                .apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        createNotificationChannel();
        startForegroundCompat(buildNotification());
        registerGlobalWatchdogs();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadStateFromPrefs(sp);

        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            if (ACTION_SET_BOOST.equals(action) || ACTION_SET_ALL.equals(action)) {
                if (intent.hasExtra(EXTRA_ENABLED)) {
                    boostEnabled = intent.getBooleanExtra(EXTRA_ENABLED, boostEnabled);
                }
                if (intent.hasExtra(EXTRA_GAIN_MB)) {
                    gainMb = intent.getIntExtra(EXTRA_GAIN_MB, gainMb);
                }
            }
            if (ACTION_SET_EQ.equals(action) || ACTION_SET_ALL.equals(action)) {
                if (intent.hasExtra(EXTRA_EQ_ENABLED)) {
                    eqEnabled = intent.getBooleanExtra(EXTRA_EQ_ENABLED, eqEnabled);
                }
                if (intent.hasExtra(EXTRA_EQ_PRESET)) {
                    String p = intent.getStringExtra(EXTRA_EQ_PRESET);
                    if (p != null) eqPresetId = p;
                }
                if (intent.hasExtra(EXTRA_EQ_BANDS)) {
                    short[] incoming = intent.getShortArrayExtra(EXTRA_EQ_BANDS);
                    if (incoming != null && incoming.length > 0) {
                        eqBandsMb = Arrays.copyOf(incoming, incoming.length);
                    }
                }
                if (intent.hasExtra(EXTRA_BASS_STRENGTH)) {
                    bassStrength = intent.getIntExtra(EXTRA_BASS_STRENGTH, bassStrength);
                }
                if (intent.hasExtra(EXTRA_VIRT_STRENGTH)) {
                    virtStrength = intent.getIntExtra(EXTRA_VIRT_STRENGTH, virtStrength);
                }
            }
            saveStateToPrefs(sp);
        }

        applyAllEffects();
        updateNotification();

        if (!isAnythingActive()) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    /** Zero-latency in-process update while dragging the boost slider. */
    public void updateBoostLive(boolean enabled, int newGainMb) {
        boostEnabled = enabled;
        gainMb = Math.max(0, Math.min(newGainMb, 3000));
        applyAllEffects();
    }

    /** Zero-latency in-process update while dragging equalizer / bass / surround sliders. */
    public void updateEqLive(boolean enabled, String presetId, short[] bands, int bass, int virt) {
        eqEnabled = enabled;
        if (presetId != null) eqPresetId = presetId;
        if (bands != null && bands.length > 0) {
            eqBandsMb = Arrays.copyOf(bands, bands.length);
        }
        bassStrength = Math.max(0, Math.min(bass, 1000));
        virtStrength = Math.max(0, Math.min(virt, 1000));
        applyAllEffects();
    }

    /** Persist current state and refresh notification (or stop service if everything is OFF). */
    public void commitState() {
        saveStateToPrefs(getSharedPreferences(PREFS, MODE_PRIVATE));
        applyAllEffects();
        updateNotification();
        if (!isAnythingActive()) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private boolean isBoostActive() {
        return boostEnabled && gainMb > 0;
    }

    private boolean isAnythingActive() {
        return isBoostActive() || eqEnabled;
    }

    private void loadStateFromPrefs(SharedPreferences sp) {
        EqSpecs specs = getEqSpecs(this);
        boostEnabled = sp.getBoolean(KEY_ENABLED, false);
        gainMb = Math.max(0, Math.min(sp.getInt(KEY_GAIN_MB, 0), 3000));
        eqEnabled = sp.getBoolean(KEY_EQ_ENABLED, false);
        eqPresetId = sp.getString(KEY_EQ_PRESET, EqPreset.ID_FLAT);
        bassStrength = Math.max(0, Math.min(sp.getInt(KEY_BASS_STRENGTH, 0), 1000));
        virtStrength = Math.max(0, Math.min(sp.getInt(KEY_VIRT_STRENGTH, 0), 1000));
        eqBandsMb = loadBandsFromPrefs(sp, specs.getBandCount());
    }

    private void saveStateToPrefs(SharedPreferences sp) {
        sp.edit()
                .putBoolean(KEY_ENABLED, boostEnabled)
                .putInt(KEY_GAIN_MB, gainMb)
                .putBoolean(KEY_EQ_ENABLED, eqEnabled)
                .putString(KEY_EQ_PRESET, eqPresetId)
                .putString(KEY_EQ_BANDS, toShortCsv(eqBandsMb))
                .putInt(KEY_BASS_STRENGTH, bassStrength)
                .putInt(KEY_VIRT_STRENGTH, virtStrength)
                .apply();
    }

    public static short[] loadBandsFromPrefs(SharedPreferences sp, int bandCount) {
        short[] parsed = parseShortCsv(sp.getString(KEY_EQ_BANDS, null));
        short[] out = new short[bandCount];
        if (parsed != null) {
            int len = Math.min(bandCount, parsed.length);
            System.arraycopy(parsed, 0, out, 0, len);
        }
        return out;
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private void updateNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification());
        }
    }

    private Notification buildNotification() {
        boolean bActive = isBoostActive();
        String text;
        if (bActive && eqEnabled) {
            int pct = gainMb / 10;
            text = "Boost +" + pct + "% • EQ Global: " + EqPreset.labelForId(eqPresetId);
        } else if (bActive) {
            int pct = gainMb / 10;
            text = "Amplificação global ativa: +" + pct + "% (+" + String.format(Locale.US, "%.1f", gainMb / 100f) + " dB)";
        } else if (eqEnabled) {
            StringBuilder sb = new StringBuilder("Equalizador global: ");
            sb.append(EqPreset.labelForId(eqPresetId));
            if (bassStrength > 0) {
                sb.append(" • Graves ").append(bassStrength / 10).append("%");
            }
            if (virtStrength > 0) {
                sb.append(" • Surround ").append(virtStrength / 10).append("%");
            }
            text = sb.toString();
        } else {
            text = "Efeitos globais desligados";
        }

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Volume Boost+")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void applyAllEffects() {
        int clampedGain = Math.max(0, Math.min(gainMb, 3000));
        boolean bActive = boostEnabled && clampedGain > 0;
        boolean eActive = eqEnabled;
        boolean anyEqActive = bActive || eActive;

        suppressListenerReassert = true;
        try {
            // 1. Global LoudnessEnhancer (session 0)
            try {
                if (loudnessEnhancer == null && bActive) {
                    loudnessEnhancer = new LoudnessEnhancer(0);
                }
                if (loudnessEnhancer != null) {
                    loudnessEnhancer.setTargetGain(bActive ? clampedGain : 0);
                    loudnessEnhancer.setEnabled(bActive);
                }
            } catch (Throwable t) {
                Log.e(TAG, "LoudnessEnhancer(0) error", t);
            }

            // 2. Global Equalizer (session 0, highest priority to override device/apps)
            try {
                if (equalizer == null && anyEqActive) {
                    equalizer = createGlobalEqualizer();
                    attachEqualizerListeners(equalizer);
                    refreshSpecsFromLiveEngine();
                }
                if (equalizer != null) {
                    short bands = equalizer.getNumberOfBands();
                    short[] range = equalizer.getBandLevelRange();
                    short minLevel = (range != null && range.length >= 2) ? range[0] : DEFAULT_MIN_MB;
                    short maxLevel = (range != null && range.length >= 2) ? range[1] : DEFAULT_MAX_MB;

                    if (eActive) {
                        // Compute user's peak band so boost lift (if active) never flattens the EQ curve
                        short maxUserBand = minLevel;
                        short[] userClamped = new short[bands];
                        for (short i = 0; i < bands; i++) {
                            short raw = (i < eqBandsMb.length) ? eqBandsMb[i] : 0;
                            short clamped = (short) Math.max(minLevel, Math.min(maxLevel, raw));
                            userClamped[i] = clamped;
                            if (clamped > maxUserBand) maxUserBand = clamped;
                        }

                        int uniformLift = 0;
                        if (bActive) {
                            int headroom = Math.max(0, maxLevel - maxUserBand);
                            int desiredLift = Math.min(maxLevel, (int) (maxLevel * (clampedGain / 2000.0f)));
                            uniformLift = Math.min(headroom, desiredLift);
                        }

                        for (short i = 0; i < bands; i++) {
                            short target = (short) Math.max(minLevel, Math.min(maxLevel, userClamped[i] + uniformLift));
                            equalizer.setBandLevel(i, target);
                        }
                        equalizer.setEnabled(true);
                        Log.i(TAG, "Global Equalizer(MAX, 0): EQ ON preset=" + eqPresetId
                                + " lift=" + uniformLift + "mB hasControl=" + equalizer.hasControl());
                    } else if (bActive) {
                        // Boost-only mode: preserve exact v2.0 extra loudness lift
                        short targetBand = (short) Math.min(maxLevel, (int) (maxLevel * (clampedGain / 2000.0f)));
                        for (short i = 0; i < bands; i++) {
                            equalizer.setBandLevel(i, targetBand);
                        }
                        equalizer.setEnabled(true);
                        Log.i(TAG, "Global Equalizer(MAX, 0): boost-only bandLevel=" + targetBand + "mB");
                    } else {
                        for (short i = 0; i < bands; i++) {
                            equalizer.setBandLevel(i, (short) 0);
                        }
                        equalizer.setEnabled(false);
                    }
                }
            } catch (Throwable t) {
                Log.e(TAG, "Equalizer(0) error", t);
            }

            // 3. Global BassBoost (session 0, highest priority)
            boolean bassActive = eActive && bassStrength > 0;
            try {
                if (bassBoost == null && bassActive) {
                    bassBoost = createGlobalBassBoost();
                    attachBassListeners(bassBoost);
                }
                if (bassBoost != null) {
                    if (bassBoost.getStrengthSupported()) {
                        bassBoost.setStrength((short) (bassActive ? Math.max(0, Math.min(bassStrength, 1000)) : 0));
                    }
                    bassBoost.setEnabled(bassActive);
                }
            } catch (Throwable t) {
                Log.e(TAG, "BassBoost(0) error", t);
            }

            // 4. Global Virtualizer / Surround (session 0, highest priority)
            boolean virtActive = eActive && virtStrength > 0;
            try {
                if (virtualizer == null && virtActive) {
                    virtualizer = createGlobalVirtualizer();
                }
                if (virtualizer != null) {
                    if (virtualizer.getStrengthSupported()) {
                        virtualizer.setStrength((short) (virtActive ? Math.max(0, Math.min(virtStrength, 1000)) : 0));
                    }
                    virtualizer.setEnabled(virtActive);
                }
            } catch (Throwable t) {
                Log.e(TAG, "Virtualizer(0) error", t);
            }
        } finally {
            suppressListenerReassert = false;
        }
    }

    private void reassertGlobalEffects(boolean forceRecreate) {
        if (!isAnythingActive()) return;
        long now = SystemClock.elapsedRealtime();

        boolean lostControl = false;
        try {
            if (equalizer != null && (!equalizer.hasControl() || !equalizer.getEnabled())) {
                lostControl = true;
            }
            if (bassBoost != null && eqEnabled && bassStrength > 0
                    && (!bassBoost.hasControl() || !bassBoost.getEnabled())) {
                lostControl = true;
            }
        } catch (Throwable t) {
            lostControl = true;
        }

        if ((forceRecreate || lostControl) && (now - lastRecreateMs) >= 600L) {
            lastRecreateMs = now;
            releaseAllEffects();
        }
        applyAllEffects();
    }

    private void scheduleReassert(long delayMs) {
        if (suppressListenerReassert || !isAnythingActive()) return;
        mainHandler.removeCallbacks(reassertRunnable);
        mainHandler.postDelayed(reassertRunnable, delayMs);
    }

    private void registerGlobalWatchdogs() {
        if (receiversRegistered) return;
        receiversRegistered = true;

        if (audioManager != null) {
            playbackCallback = new AudioManager.AudioPlaybackCallback() {
                @Override
                public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                    if (configs != null && !configs.isEmpty()) {
                        scheduleReassert(200L);
                    }
                }
            };
            try {
                audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler);
            } catch (Throwable t) {
                Log.w(TAG, "Could not register AudioPlaybackCallback", t);
            }

            deviceCallback = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                    if (isAnythingActive()) {
                        mainHandler.removeCallbacks(routeReassertRunnable);
                        mainHandler.postDelayed(routeReassertRunnable, 350L);
                    }
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                    if (isAnythingActive()) {
                        mainHandler.removeCallbacks(routeReassertRunnable);
                        mainHandler.postDelayed(routeReassertRunnable, 350L);
                    }
                }
            };
            try {
                audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler);
            } catch (Throwable t) {
                Log.w(TAG, "Could not register AudioDeviceCallback", t);
            }
        }

        audioSessionReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) return;
                String action = intent.getAction();
                if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(action)
                        || AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(action)) {
                    scheduleReassert(250L);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(audioSessionReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(audioSessionReceiver, filter);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not register audio session receiver", t);
        }
    }

    private void unregisterGlobalWatchdogs() {
        if (!receiversRegistered) return;
        receiversRegistered = false;
        mainHandler.removeCallbacks(reassertRunnable);
        mainHandler.removeCallbacks(routeReassertRunnable);

        if (audioManager != null) {
            if (playbackCallback != null) {
                try {
                    audioManager.unregisterAudioPlaybackCallback(playbackCallback);
                } catch (Throwable ignored) {}
                playbackCallback = null;
            }
            if (deviceCallback != null) {
                try {
                    audioManager.unregisterAudioDeviceCallback(deviceCallback);
                } catch (Throwable ignored) {}
                deviceCallback = null;
            }
        }
        if (audioSessionReceiver != null) {
            try {
                unregisterReceiver(audioSessionReceiver);
            } catch (Throwable ignored) {}
            audioSessionReceiver = null;
        }
    }

    private void attachEqualizerListeners(Equalizer eq) {
        if (eq == null) return;
        try {
            eq.setControlStatusListener((effect, controlGranted) -> {
                if (!controlGranted && isAnythingActive()) {
                    Log.w(TAG, "Global Equalizer lost control — reclaiming");
                    scheduleReassert(400L);
                }
            });
            eq.setEnableStatusListener((effect, enabled) -> {
                if (!enabled && isAnythingActive()) {
                    Log.w(TAG, "Global Equalizer externally disabled — re-enabling");
                    scheduleReassert(400L);
                }
            });
        } catch (Throwable ignored) {}
    }

    private void attachBassListeners(BassBoost bb) {
        if (bb == null) return;
        try {
            bb.setControlStatusListener((effect, controlGranted) -> {
                if (!controlGranted && eqEnabled && bassStrength > 0) {
                    scheduleReassert(400L);
                }
            });
            bb.setEnableStatusListener((effect, enabled) -> {
                if (!enabled && eqEnabled && bassStrength > 0) {
                    scheduleReassert(400L);
                }
            });
        } catch (Throwable ignored) {}
    }

    private void refreshSpecsFromLiveEngine() {
        if (equalizer == null) return;
        try {
            short count = equalizer.getNumberOfBands();
            if (count >= 3 && count <= 16) {
                int[] freqs = new int[count];
                for (short i = 0; i < count; i++) {
                    freqs[i] = Math.max(20, equalizer.getCenterFreq(i) / 1000);
                }
                short[] range = equalizer.getBandLevelRange();
                short minMb = (range != null && range.length >= 2) ? range[0] : DEFAULT_MIN_MB;
                short maxMb = (range != null && range.length >= 2) ? range[1] : DEFAULT_MAX_MB;
                EqSpecs prev = cachedSpecs;
                boolean bassOk = prev != null ? prev.bassSupported : true;
                boolean virtOk = prev != null ? prev.virtSupported : true;
                cachedSpecs = new EqSpecs(freqs, minMb, maxMb, bassOk, virtOk);
                saveSpecsToPrefs(getSharedPreferences(PREFS, MODE_PRIVATE), cachedSpecs);
            }
        } catch (Throwable ignored) {}
    }

    private static Equalizer createGlobalEqualizer() {
        int[] priorities = new int[]{Integer.MAX_VALUE, 1000, 0};
        for (int p : priorities) {
            try {
                return new Equalizer(p, 0);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static BassBoost createGlobalBassBoost() {
        int[] priorities = new int[]{Integer.MAX_VALUE, 1000, 0};
        for (int p : priorities) {
            try {
                return new BassBoost(p, 0);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static Virtualizer createGlobalVirtualizer() {
        int[] priorities = new int[]{Integer.MAX_VALUE, 1000, 0};
        for (int p : priorities) {
            try {
                return new Virtualizer(p, 0);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private void releaseAllEffects() {
        suppressListenerReassert = true;
        try {
            if (loudnessEnhancer != null) {
                try {
                    loudnessEnhancer.setEnabled(false);
                    loudnessEnhancer.release();
                } catch (Throwable ignored) {}
                loudnessEnhancer = null;
            }
            if (equalizer != null) {
                try {
                    equalizer.setEnabled(false);
                    equalizer.release();
                } catch (Throwable ignored) {}
                equalizer = null;
            }
            if (bassBoost != null) {
                try {
                    bassBoost.setEnabled(false);
                    bassBoost.release();
                } catch (Throwable ignored) {}
                bassBoost = null;
            }
            if (virtualizer != null) {
                try {
                    virtualizer.setEnabled(false);
                    virtualizer.release();
                } catch (Throwable ignored) {}
                virtualizer = null;
            }
        } finally {
            suppressListenerReassert = false;
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Volume Boost+",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    @Override
    public void onDestroy() {
        unregisterGlobalWatchdogs();
        releaseAllEffects();
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static String toIntCsv(int[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static int[] parseIntCsv(String csv) {
        if (csv == null || csv.trim().isEmpty()) return null;
        String[] parts = csv.split(",");
        int[] out = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                out[i] = Integer.parseInt(parts[i].trim());
            }
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String toShortCsv(short[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static short[] parseShortCsv(String csv) {
        if (csv == null || csv.trim().isEmpty()) return null;
        String[] parts = csv.split(",");
        short[] out = new short[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                out[i] = Short.parseShort(parts[i].trim());
            }
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
