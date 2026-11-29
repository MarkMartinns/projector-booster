package com.local.projectorboost;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int COLOR_BG = Color.parseColor("#0F0F0F");
    private static final int COLOR_CARD = Color.parseColor("#1B1B1E");
    private static final int COLOR_CARD_BORDER = Color.parseColor("#2A2A2E");
    private static final int COLOR_DIVIDER = Color.parseColor("#26262C");
    private static final int COLOR_CHIP = Color.parseColor("#27272B");
    private static final int COLOR_CHIP_SELECTED = Color.parseColor("#3D121D");
    private static final int COLOR_ACCENT = Color.parseColor("#FF0033");
    private static final int COLOR_ACCENT_SOFT = Color.parseColor("#FF4D6D");
    private static final int COLOR_AMBER = Color.parseColor("#FFB300");
    private static final int COLOR_GREEN = Color.parseColor("#00E676");
    private static final int COLOR_CYAN = Color.parseColor("#4FC3F7");
    private static final int COLOR_TEXT = Color.parseColor("#F5F5F7");
    private static final int COLOR_MUTED = Color.parseColor("#9A9AA2");
    private static final int COLOR_DIM = Color.parseColor("#62626B");
    private static final int COLOR_TRACK_OFF = Color.parseColor("#38383E");

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable debouncedCommit = this::dispatchAllToService;

    private AudioManager audioManager;
    private BoostService.EqSpecs eqSpecs;

    // Boost controls
    private TextView boostPercentText;
    private TextView boostDbText;
    private TextView badgeText;
    private SeekBar boostSeekBar;
    private Switch masterSwitch;

    // Equalizer controls
    private Switch eqSwitch;
    private TextView eqBadgeText;
    private EqCurveView eqCurveView;
    private TextView[] presetChips;
    private boolean[] presetChipSelected;
    private SeekBar[] bandSeekBars;
    private TextView[] bandValueTexts;
    private TextView[] bandLabelTexts;
    private SeekBar bassSeekBar;
    private TextView bassValueText;
    private SeekBar virtSeekBar;
    private TextView virtValueText;

    // System volume controls
    private TextView sysVolText;
    private SeekBar sysVolSeekBar;

    // State
    private int currentGainMb = 0;
    private boolean boostEnabled = false;
    private boolean eqEnabled = false;
    private String currentPresetId = EqPreset.ID_FLAT;
    private short[] currentBandsMb;
    private int bassStrength = 0;
    private int virtStrength = 0;

    private boolean updatingUi = false;
    private AnimatorSet activeEqAnim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.setStatusBarColor(COLOR_BG);
        window.setNavigationBarColor(COLOR_BG);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        eqSpecs = BoostService.getEqSpecs(this);

        SharedPreferences sp = getSharedPreferences(BoostService.PREFS, MODE_PRIVATE);
        boostEnabled = sp.getBoolean(BoostService.KEY_ENABLED, false);
        currentGainMb = sp.getInt(BoostService.KEY_GAIN_MB, 0);
        eqEnabled = sp.getBoolean(BoostService.KEY_EQ_ENABLED, false);
        currentPresetId = sp.getString(BoostService.KEY_EQ_PRESET, EqPreset.ID_FLAT);
        currentBandsMb = BoostService.loadBandsFromPrefs(sp, eqSpecs.getBandCount());
        bassStrength = Math.max(0, Math.min(sp.getInt(BoostService.KEY_BASS_STRENGTH, 0), 1000));
        virtStrength = Math.max(0, Math.min(sp.getInt(BoostService.KEY_VIRT_STRENGTH, 0), 1000));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(dp(20), dp(24), dp(20), dp(28));

        int screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        int maxColPx = dp(640);
        int colWidth = (screenWidthPx - dp(40)) > maxColPx
                ? maxColPx
                : LinearLayout.LayoutParams.MATCH_PARENT;

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutParams(new LinearLayout.LayoutParams(colWidth, LinearLayout.LayoutParams.WRAP_CONTENT));

        column.addView(buildHeader());
        column.addView(buildBoostCard());
        column.addView(makeSpacer(16));
        column.addView(buildEqualizerCard());
        column.addView(makeSpacer(16));
        column.addView(buildSystemVolumeCard());
        column.addView(buildFooterHint());

        container.addView(column);
        scroll.addView(container);
        setContentView(scroll);

        refreshAllUi();
        boostSeekBar.requestFocus();

        // Ensure service is running if user previously left Boost or Equalizer enabled
        if ((boostEnabled && currentGainMb > 0) || eqEnabled) {
            dispatchAllToService();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (audioManager != null && sysVolSeekBar != null) {
            int maxSys = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int curSys = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            sysVolSeekBar.setMax(maxSys);
            sysVolSeekBar.setProgress(curSys);
            updateSysVolLabel(curSys, maxSys);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(debouncedCommit);
        BoostService svc = BoostService.getInstance();
        if (svc != null) {
            svc.commitState();
        }
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, dp(4), dp(18));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        logoLp.setMarginEnd(dp(14));
        logo.setLayoutParams(logoLp);
        header.addView(logo);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("Volume Boost+");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Amplificador e equalizador global para todo o dispositivo");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(13f);
        titleCol.addView(subtitle);

        header.addView(titleCol);
        return header;
    }

    private View buildBoostCard() {
        LinearLayout boostCard = makeCard();

        // Top row: label + master switch
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView switchLabel = new TextView(this);
        switchLabel.setText("Amplificação ativa");
        switchLabel.setTextColor(COLOR_TEXT);
        switchLabel.setTextSize(16f);
        switchLabel.setTypeface(Typeface.DEFAULT_BOLD);
        switchLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(switchLabel);

        masterSwitch = makeAccentSwitch(boostEnabled && currentGainMb > 0);
        masterSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (updatingUi) return;
            btn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (checked) {
                int target = currentGainMb <= 0 ? 1500 : currentGainMb;
                animateBoostTo(true, target);
            } else {
                boostEnabled = false;
                dispatchAllToService();
                refreshBoostUi();
            }
        });
        topRow.addView(masterSwitch);
        boostCard.addView(topRow);

        // Big readout + status badge
        LinearLayout readoutRow = new LinearLayout(this);
        readoutRow.setOrientation(LinearLayout.HORIZONTAL);
        readoutRow.setGravity(Gravity.BOTTOM);
        readoutRow.setPadding(0, dp(16), 0, dp(12));

        boostPercentText = new TextView(this);
        boostPercentText.setTextColor(COLOR_TEXT);
        boostPercentText.setTextSize(40f);
        boostPercentText.setTypeface(Typeface.DEFAULT_BOLD);
        readoutRow.addView(boostPercentText);

        boostDbText = new TextView(this);
        boostDbText.setTextColor(COLOR_MUTED);
        boostDbText.setTextSize(16f);
        boostDbText.setPadding(dp(10), 0, 0, dp(7));
        boostDbText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        readoutRow.addView(boostDbText);

        badgeText = new TextView(this);
        badgeText.setTextSize(11f);
        badgeText.setTypeface(Typeface.DEFAULT_BOLD);
        badgeText.setPadding(dp(12), dp(5), dp(12), dp(5));
        readoutRow.addView(badgeText);

        boostCard.addView(readoutRow);

        // Smooth Boost SeekBar (0..300 => 0%..300% => 0..3000 mB)
        boostSeekBar = new SeekBar(this);
        boostSeekBar.setMax(300);
        boostSeekBar.setKeyProgressIncrement(15);
        boostSeekBar.setProgress(currentGainMb / 10);
        boostSeekBar.setProgressTintList(ColorStateList.valueOf(COLOR_ACCENT));
        boostSeekBar.setProgressBackgroundTintList(ColorStateList.valueOf(COLOR_TRACK_OFF));
        boostSeekBar.setThumbTintList(ColorStateList.valueOf(COLOR_TEXT));
        boostSeekBar.setPadding(dp(6), dp(10), dp(6), dp(10));
        boostSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentGainMb = progress * 10;
                if (fromUser) {
                    boostEnabled = progress > 0;
                    pushLiveBoost();
                    scheduleCommit();
                }
                refreshBoostUi();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                seekBar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                flushCommit();
            }
        });
        boostCard.addView(boostSeekBar);

        // Quick boost chips (0%, +100%, +200%, +300%)
        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsRow.setGravity(Gravity.CENTER);
        presetsRow.setPadding(0, dp(8), 0, 0);

        int[] presets = new int[]{0, 100, 200, 300};
        String[] labels = new String[]{"0%", "+100%", "+200%", "+300%"};
        for (int i = 0; i < presets.length; i++) {
            final int pct = presets[i];
            TextView chip = makeChip(labels[i], false);
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                animateBoostTo(pct > 0, pct * 10);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(4), 0, dp(4), 0);
            chip.setLayoutParams(clp);
            presetsRow.addView(chip);
        }
        boostCard.addView(presetsRow);

        return boostCard;
    }

    private View buildEqualizerCard() {
        LinearLayout card = makeCard();

        // ── Header row: title + subtitle + status pill + master switch ──
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        titleWrap.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView eqTitle = new TextView(this);
        eqTitle.setText("Equalizador global");
        eqTitle.setTextColor(COLOR_TEXT);
        eqTitle.setTextSize(16f);
        eqTitle.setTypeface(Typeface.DEFAULT_BOLD);
        titleWrap.addView(eqTitle);

        TextView eqSub = new TextView(this);
        eqSub.setText("Sobrescreve o áudio de todo o dispositivo");
        eqSub.setTextColor(COLOR_MUTED);
        eqSub.setTextSize(12f);
        titleWrap.addView(eqSub);

        topRow.addView(titleWrap);

        eqBadgeText = new TextView(this);
        eqBadgeText.setTextSize(10.5f);
        eqBadgeText.setTypeface(Typeface.DEFAULT_BOLD);
        eqBadgeText.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bLp.setMarginEnd(dp(10));
        eqBadgeText.setLayoutParams(bLp);
        topRow.addView(eqBadgeText);

        eqSwitch = makeAccentSwitch(eqEnabled);
        eqSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (updatingUi) return;
            btn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            eqEnabled = checked;
            dispatchAllToService();
            refreshEqUi();
        });
        topRow.addView(eqSwitch);
        card.addView(topRow);

        // ── Live EQ Curve Visualizer ──
        eqCurveView = new EqCurveView(this);
        LinearLayout.LayoutParams curveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(116)
        );
        curveLp.setMargins(0, dp(16), 0, dp(14));
        eqCurveView.setLayoutParams(curveLp);
        card.addView(eqCurveView);

        // ── Presets Section Header + Reset button ──
        LinearLayout presetHeader = new LinearLayout(this);
        presetHeader.setOrientation(LinearLayout.HORIZONTAL);
        presetHeader.setGravity(Gravity.CENTER_VERTICAL);
        presetHeader.setPadding(0, 0, 0, dp(8));

        TextView presetLabel = new TextView(this);
        presetLabel.setText("Perfis de som");
        presetLabel.setTextColor(COLOR_MUTED);
        presetLabel.setTextSize(12.5f);
        presetLabel.setTypeface(Typeface.DEFAULT_BOLD);
        presetLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        presetHeader.addView(presetLabel);

        TextView resetBtn = makeSmallActionChip("Zerar");
        resetBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            EqPreset flat = EqPreset.findById(EqPreset.ID_FLAT);
            if (flat != null) {
                applyPresetAnimated(flat, false);
            }
        });
        presetHeader.addView(resetBtn);
        card.addView(presetHeader);

        // ── Preset Chips (2 clean rows of 4 for effortless Touch + D-pad navigation) ──
        EqPreset[] presets = EqPreset.BUILT_IN;
        presetChips = new TextView[presets.length];
        presetChipSelected = new boolean[presets.length];
        int perRow = 4;
        for (int rowStart = 0; rowStart < presets.length; rowStart += perRow) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, dp(6));
            for (int col = 0; col < perRow; col++) {
                int idx = rowStart + col;
                if (idx < presets.length) {
                    final EqPreset preset = presets[idx];
                    boolean isSel = eqEnabled && preset.id.equals(currentPresetId);
                    presetChipSelected[idx] = isSel;
                    TextView chip = makeChip(preset.label, isSel);
                    chip.setTextSize(12f);
                    chip.setPadding(dp(4), dp(9), dp(4), dp(9));
                    chip.setOnClickListener(v -> {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        boolean autoEnable = !EqPreset.ID_FLAT.equals(preset.id);
                        applyPresetAnimated(preset, autoEnable);
                    });
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    clp.setMargins(dp(3), 0, dp(3), 0);
                    chip.setLayoutParams(clp);
                    presetChips[idx] = chip;
                    row.addView(chip);
                } else {
                    View empty = new View(this);
                    empty.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                    row.addView(empty);
                }
            }
            card.addView(row);
        }

        // ── Band Sliders (dynamic for device's real frequency bands) ──
        int bandCount = eqSpecs.getBandCount();
        bandSeekBars = new SeekBar[bandCount];
        bandValueTexts = new TextView[bandCount];
        bandLabelTexts = new TextView[bandCount];

        int maxProg = Math.max(10, (eqSpecs.maxLevelMb - eqSpecs.minLevelMb) / 10);

        LinearLayout bandsContainer = new LinearLayout(this);
        bandsContainer.setOrientation(LinearLayout.VERTICAL);
        bandsContainer.setPadding(0, dp(8), 0, dp(4));

        for (int i = 0; i < bandCount; i++) {
            final int bandIdx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            TextView freqLabel = new TextView(this);
            freqLabel.setText(EqPreset.formatFreq(eqSpecs.centerFreqsHz[i]));
            freqLabel.setTextColor(COLOR_TEXT);
            freqLabel.setTextSize(13f);
            freqLabel.setTypeface(Typeface.DEFAULT_BOLD);
            freqLabel.setLayoutParams(new LinearLayout.LayoutParams(dp(58), LinearLayout.LayoutParams.WRAP_CONTENT));
            bandLabelTexts[i] = freqLabel;
            row.addView(freqLabel);

            SeekBar sb = new SeekBar(this);
            sb.setMax(maxProg);
            sb.setKeyProgressIncrement(10); // 1.0 dB step per D-pad left/right press
            sb.setProgress(mbToProgress(currentBandsMb[i]));
            sb.setProgressBackgroundTintList(ColorStateList.valueOf(COLOR_TRACK_OFF));
            sb.setThumbTintList(ColorStateList.valueOf(COLOR_TEXT));
            sb.setPadding(dp(8), dp(8), dp(8), dp(8));
            sb.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    short mb = progressToMb(progress);
                    if (fromUser && Math.abs(mb) <= 20) {
                        mb = 0;
                    }
                    currentBandsMb[bandIdx] = mb;
                    if (fromUser) {
                        cancelActiveEqAnim();
                        eqEnabled = true;
                        currentPresetId = EqPreset.ID_CUSTOM;
                        pushLiveEq();
                        scheduleCommit();
                    }
                    refreshEqUi();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    seekBar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    flushCommit();
                }
            });
            bandSeekBars[i] = sb;
            row.addView(sb);

            TextView valText = new TextView(this);
            valText.setTextSize(12.5f);
            valText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            valText.setGravity(Gravity.END);
            valText.setLayoutParams(new LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT));
            bandValueTexts[i] = valText;
            row.addView(valText);

            bandsContainer.addView(row);
        }
        card.addView(bandsContainer);

        // ── Extra Global Audio FX: Bass Boost & Virtualizer / Surround ──
        if (eqSpecs.bassSupported || eqSpecs.virtSupported) {
            View divider = new View(this);
            divider.setBackgroundColor(COLOR_DIVIDER);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
            divLp.setMargins(0, dp(12), 0, dp(12));
            divider.setLayoutParams(divLp);
            card.addView(divider);
        }

        if (eqSpecs.bassSupported) {
            FxRow bassRow = buildFxSliderBlock(
                    "Reforço de graves (Bass Boost)",
                    bassStrength / 10,
                    (progress, fromUser) -> {
                        bassStrength = progress * 10;
                        if (fromUser) {
                            cancelActiveEqAnim();
                            eqEnabled = true;
                            currentPresetId = EqPreset.ID_CUSTOM;
                            pushLiveEq();
                            scheduleCommit();
                        }
                        refreshEqUi();
                    }
            );
            bassValueText = bassRow.valueText;
            bassSeekBar = bassRow.seekBar;
            card.addView(bassRow.root);
        }

        if (eqSpecs.virtSupported) {
            if (eqSpecs.bassSupported) {
                card.addView(makeSpacer(8));
            }
            FxRow virtRow = buildFxSliderBlock(
                    "Efeito espacial (Surround)",
                    virtStrength / 10,
                    (progress, fromUser) -> {
                        virtStrength = progress * 10;
                        if (fromUser) {
                            cancelActiveEqAnim();
                            eqEnabled = true;
                            currentPresetId = EqPreset.ID_CUSTOM;
                            pushLiveEq();
                            scheduleCommit();
                        }
                        refreshEqUi();
                    }
            );
            virtValueText = virtRow.valueText;
            virtSeekBar = virtRow.seekBar;
            card.addView(virtRow.root);
        }

        return card;
    }

    private interface FxSliderCallback {
        void onChanged(int progress, boolean fromUser);
    }

    private static final class FxRow {
        final LinearLayout root;
        final TextView valueText;
        final SeekBar seekBar;

        FxRow(LinearLayout root, TextView valueText, SeekBar seekBar) {
            this.root = root;
            this.valueText = valueText;
            this.seekBar = seekBar;
        }
    }

    private FxRow buildFxSliderBlock(String title, int initialPercent, FxSliderCallback cb) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextColor(COLOR_TEXT);
        label.setTextSize(13.5f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(label);

        TextView val = new TextView(this);
        val.setTextColor(COLOR_MUTED);
        val.setTextSize(13f);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        header.addView(val);
        block.addView(header);

        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setKeyProgressIncrement(5);
        sb.setProgress(initialPercent);
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(COLOR_TRACK_OFF));
        sb.setThumbTintList(ColorStateList.valueOf(COLOR_TEXT));
        sb.setPadding(dp(6), dp(8), dp(6), dp(4));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                cb.onChanged(progress, fromUser);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                seekBar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                flushCommit();
            }
        });
        block.addView(sb);

        return new FxRow(block, val, sb);
    }

    private View buildSystemVolumeCard() {
        LinearLayout sysCard = makeCard();
        LinearLayout sysHeader = new LinearLayout(this);
        sysHeader.setOrientation(LinearLayout.HORIZONTAL);
        sysHeader.setGravity(Gravity.CENTER_VERTICAL);
        sysHeader.setPadding(0, 0, 0, dp(8));

        TextView sysLabel = new TextView(this);
        sysLabel.setText("Volume do sistema");
        sysLabel.setTextColor(COLOR_TEXT);
        sysLabel.setTextSize(15f);
        sysLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sysLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        sysHeader.addView(sysLabel);

        sysVolText = new TextView(this);
        sysVolText.setTextColor(COLOR_MUTED);
        sysVolText.setTextSize(14f);
        sysVolText.setTypeface(Typeface.DEFAULT_BOLD);
        sysHeader.addView(sysVolText);
        sysCard.addView(sysHeader);

        int maxSys = audioManager != null ? audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 100;
        int curSys = audioManager != null ? audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;

        sysVolSeekBar = new SeekBar(this);
        sysVolSeekBar.setMax(maxSys);
        sysVolSeekBar.setProgress(curSys);
        sysVolSeekBar.setProgressTintList(ColorStateList.valueOf(COLOR_TEXT));
        sysVolSeekBar.setProgressBackgroundTintList(ColorStateList.valueOf(COLOR_TRACK_OFF));
        sysVolSeekBar.setThumbTintList(ColorStateList.valueOf(COLOR_TEXT));
        sysVolSeekBar.setPadding(dp(6), dp(10), dp(6), dp(6));
        sysVolSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && audioManager != null) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                }
                updateSysVolLabel(progress, maxSys);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        sysCard.addView(sysVolSeekBar);
        updateSysVolLabel(curSys, maxSys);

        return sysCard;
    }

    private View buildFooterHint() {
        TextView hint = new TextView(this);
        hint.setText("O equalizador e o amplificador atuam com prioridade máxima na saída global do dispositivo, sobrescrevendo todos os apps em reprodução.");
        hint.setTextColor(COLOR_MUTED);
        hint.setTextSize(12f);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(16), dp(12), dp(8));
        return hint;
    }

    // ── Actions & Animations ──

    private void animateBoostTo(boolean enabled, int targetGainMb) {
        boostEnabled = enabled;
        currentGainMb = targetGainMb;
        int targetProgress = targetGainMb / 10;
        ObjectAnimator anim = ObjectAnimator.ofInt(boostSeekBar, "progress", boostSeekBar.getProgress(), targetProgress);
        anim.setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.start();
        dispatchAllToService();
        refreshBoostUi();
    }

    private void applyPresetAnimated(EqPreset preset, boolean autoEnable) {
        cancelActiveEqAnim();
        if (autoEnable) {
            eqEnabled = true;
        }
        currentPresetId = preset.id;

        short[] targetBands = preset.computeBandLevels(
                eqSpecs.centerFreqsHz, eqSpecs.minLevelMb, eqSpecs.maxLevelMb);
        int targetBass = eqSpecs.bassSupported ? preset.bassStrength : 0;
        int targetVirt = eqSpecs.virtSupported ? preset.virtStrength : 0;

        // Immediately apply audio so there is zero delay in what the user hears
        currentBandsMb = Arrays.copyOf(targetBands, targetBands.length);
        bassStrength = targetBass;
        virtStrength = targetVirt;
        dispatchAllToService();

        // Smoothly animate UI sliders + curve to target values
        List<Animator> anims = new ArrayList<>();
        for (int i = 0; i < bandSeekBars.length; i++) {
            int targetProg = mbToProgress(targetBands[i]);
            ObjectAnimator a = ObjectAnimator.ofInt(bandSeekBars[i], "progress", bandSeekBars[i].getProgress(), targetProg);
            anims.add(a);
        }
        if (bassSeekBar != null) {
            anims.add(ObjectAnimator.ofInt(bassSeekBar, "progress", bassSeekBar.getProgress(), targetBass / 10));
        }
        if (virtSeekBar != null) {
            anims.add(ObjectAnimator.ofInt(virtSeekBar, "progress", virtSeekBar.getProgress(), targetVirt / 10));
        }

        AnimatorSet set = new AnimatorSet();
        set.playTogether(anims);
        set.setDuration(240);
        set.setInterpolator(new DecelerateInterpolator());
        activeEqAnim = set;
        set.start();

        refreshEqUi();
    }

    private void cancelActiveEqAnim() {
        if (activeEqAnim != null) {
            activeEqAnim.cancel();
            activeEqAnim = null;
        }
    }

    // ── Service Sync (0ms live + debounced persist) ──

    private void pushLiveBoost() {
        BoostService svc = BoostService.getInstance();
        if (svc != null) {
            svc.updateBoostLive(boostEnabled, currentGainMb);
        } else if ((boostEnabled && currentGainMb > 0) || eqEnabled) {
            dispatchAllToService();
        }
    }

    private void pushLiveEq() {
        BoostService svc = BoostService.getInstance();
        if (svc != null) {
            svc.updateEqLive(eqEnabled, currentPresetId, currentBandsMb, bassStrength, virtStrength);
        } else if (eqEnabled || (boostEnabled && currentGainMb > 0)) {
            dispatchAllToService();
        }
    }

    private void scheduleCommit() {
        uiHandler.removeCallbacks(debouncedCommit);
        uiHandler.postDelayed(debouncedCommit, 350L);
    }

    private void flushCommit() {
        uiHandler.removeCallbacks(debouncedCommit);
        dispatchAllToService();
    }

    private void dispatchAllToService() {
        uiHandler.removeCallbacks(debouncedCommit);

        // Always persist immediately in prefs so state survives even if service stops
        SharedPreferences sp = getSharedPreferences(BoostService.PREFS, MODE_PRIVATE);
        sp.edit()
                .putBoolean(BoostService.KEY_ENABLED, boostEnabled)
                .putInt(BoostService.KEY_GAIN_MB, currentGainMb)
                .putBoolean(BoostService.KEY_EQ_ENABLED, eqEnabled)
                .putString(BoostService.KEY_EQ_PRESET, currentPresetId)
                .putString(BoostService.KEY_EQ_BANDS, BoostService.toShortCsv(currentBandsMb))
                .putInt(BoostService.KEY_BASS_STRENGTH, bassStrength)
                .putInt(BoostService.KEY_VIRT_STRENGTH, virtStrength)
                .apply();

        boolean shouldRun = (boostEnabled && currentGainMb > 0) || eqEnabled;
        BoostService live = BoostService.getInstance();
        if (!shouldRun) {
            if (live != null) {
                live.updateBoostLive(boostEnabled, currentGainMb);
                live.updateEqLive(eqEnabled, currentPresetId, currentBandsMb, bassStrength, virtStrength);
                live.commitState();
            }
            return;
        }
        if (live != null) {
            live.updateBoostLive(boostEnabled, currentGainMb);
            live.updateEqLive(eqEnabled, currentPresetId, currentBandsMb, bassStrength, virtStrength);
            live.commitState();
            return;
        }

        Intent svc = new Intent(this, BoostService.class);
        svc.setAction(BoostService.ACTION_SET_ALL);
        svc.putExtra(BoostService.EXTRA_ENABLED, boostEnabled);
        svc.putExtra(BoostService.EXTRA_GAIN_MB, currentGainMb);
        svc.putExtra(BoostService.EXTRA_EQ_ENABLED, eqEnabled);
        svc.putExtra(BoostService.EXTRA_EQ_PRESET, currentPresetId);
        svc.putExtra(BoostService.EXTRA_EQ_BANDS, currentBandsMb);
        svc.putExtra(BoostService.EXTRA_BASS_STRENGTH, bassStrength);
        svc.putExtra(BoostService.EXTRA_VIRT_STRENGTH, virtStrength);
        startForegroundService(svc);
    }

    // ── UI Refresh ──

    private void refreshAllUi() {
        refreshBoostUi();
        refreshEqUi();
    }

    private void refreshBoostUi() {
        updatingUi = true;
        boolean active = boostEnabled && currentGainMb > 0;
        masterSwitch.setChecked(active);
        int pct = active ? (currentGainMb / 10) : 0;
        float db = active ? (currentGainMb / 100f) : 0f;

        boostPercentText.setText("+" + pct + "%");
        boostDbText.setText(String.format(Locale.US, "+%.1f dB", db));

        String badge;
        int badgeBg;
        int badgeFg;
        if (!active) {
            badge = "DESLIGADO";
            badgeBg = Color.parseColor("#2A2A2E");
            badgeFg = COLOR_MUTED;
        } else if (pct <= 120) {
            badge = "MODERADO";
            badgeBg = Color.parseColor("#1B3A2A");
            badgeFg = COLOR_GREEN;
        } else if (pct <= 220) {
            badge = "ALTO";
            badgeBg = Color.parseColor("#3D2E14");
            badgeFg = COLOR_AMBER;
        } else {
            badge = "ULTRA";
            badgeBg = Color.parseColor("#3F121D");
            badgeFg = COLOR_ACCENT;
        }
        badgeText.setText(badge);
        badgeText.setTextColor(badgeFg);
        badgeText.setBackground(makePill(badgeBg));
        updatingUi = false;
    }

    private void refreshEqUi() {
        updatingUi = true;
        eqSwitch.setChecked(eqEnabled);

        if (eqEnabled) {
            String presetUpper = EqPreset.labelForId(currentPresetId).toUpperCase(Locale.ROOT);
            if (presetUpper.length() > 11) {
                presetUpper = presetUpper.substring(0, 10) + ".";
            }
            eqBadgeText.setText(presetUpper);
            eqBadgeText.setTextColor(COLOR_GREEN);
            eqBadgeText.setBackground(makePill(Color.parseColor("#1B3A2A")));
        } else {
            eqBadgeText.setText("DESLIGADO");
            eqBadgeText.setTextColor(COLOR_MUTED);
            eqBadgeText.setBackground(makePill(Color.parseColor("#2A2A2E")));
        }

        // Update preset chip selection styling only when selection changes (prevents D-pad focus flicker)
        EqPreset[] presets = EqPreset.BUILT_IN;
        for (int i = 0; i < presets.length; i++) {
            boolean selected = eqEnabled && presets[i].id.equals(currentPresetId);
            if (presetChipSelected[i] != selected) {
                presetChipSelected[i] = selected;
                presetChips[i].setBackground(makeChipBackground(selected));
            }
            presetChips[i].setTextColor(selected ? COLOR_TEXT : (eqEnabled ? COLOR_TEXT : COLOR_MUTED));
        }

        // Update band sliders + dB labels
        int tintColor = eqEnabled ? COLOR_ACCENT : Color.parseColor("#54545E");
        for (int i = 0; i < bandSeekBars.length; i++) {
            short mb = currentBandsMb[i];
            float db = mb / 100f;
            String sign = db > 0.04f ? "+" : "";
            bandValueTexts[i].setText(String.format(Locale.US, "%s%.1f dB", sign, db));
            if (!eqEnabled) {
                bandValueTexts[i].setTextColor(COLOR_DIM);
                bandLabelTexts[i].setTextColor(COLOR_MUTED);
            } else if (mb > 0) {
                bandValueTexts[i].setTextColor(COLOR_ACCENT_SOFT);
                bandLabelTexts[i].setTextColor(COLOR_TEXT);
            } else if (mb < 0) {
                bandValueTexts[i].setTextColor(COLOR_CYAN);
                bandLabelTexts[i].setTextColor(COLOR_TEXT);
            } else {
                bandValueTexts[i].setTextColor(COLOR_MUTED);
                bandLabelTexts[i].setTextColor(COLOR_TEXT);
            }
            bandSeekBars[i].setProgressTintList(ColorStateList.valueOf(tintColor));
        }

        // Update Bass Boost & Surround
        if (bassValueText != null && bassSeekBar != null) {
            int pct = bassStrength / 10;
            bassValueText.setText(pct + "%");
            bassValueText.setTextColor(eqEnabled && pct > 0 ? COLOR_ACCENT_SOFT : COLOR_MUTED);
            bassSeekBar.setProgressTintList(ColorStateList.valueOf(tintColor));
        }
        if (virtValueText != null && virtSeekBar != null) {
            int pct = virtStrength / 10;
            virtValueText.setText(pct + "%");
            virtValueText.setTextColor(eqEnabled && pct > 0 ? COLOR_CYAN : COLOR_MUTED);
            virtSeekBar.setProgressTintList(ColorStateList.valueOf(eqEnabled ? COLOR_CYAN : Color.parseColor("#54545E")));
        }

        // Update live frequency curve
        eqCurveView.setData(
                eqSpecs.centerFreqsHz,
                currentBandsMb,
                eqSpecs.minLevelMb,
                eqSpecs.maxLevelMb,
                eqEnabled
        );
        updatingUi = false;
    }

    private void updateSysVolLabel(int cur, int max) {
        int pct = max > 0 ? Math.round((cur * 100f) / max) : 0;
        sysVolText.setText(pct + "%");
    }

    // ── Helpers ──

    private int mbToProgress(short mb) {
        int maxProg = Math.max(10, (eqSpecs.maxLevelMb - eqSpecs.minLevelMb) / 10);
        int prog = Math.round((mb - eqSpecs.minLevelMb) / 10f);
        return Math.max(0, Math.min(maxProg, prog));
    }

    private short progressToMb(int progress) {
        int mb = eqSpecs.minLevelMb + progress * 10;
        return (short) Math.max(eqSpecs.minLevelMb, Math.min(eqSpecs.maxLevelMb, mb));
    }

    private Switch makeAccentSwitch(boolean checked) {
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setThumbTintList(ColorStateList.valueOf(COLOR_TEXT));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{COLOR_ACCENT, Color.parseColor("#3A3A40")}
        ));
        return sw;
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), COLOR_CARD_BORDER);
        card.setBackground(bg);
        return card;
    }

    private TextView makeChip(String text, boolean selected) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(8), dp(10), dp(8), dp(10));
        tv.setSingleLine(true);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setBackground(makeChipBackground(selected));
        return tv;
    }

    private TextView makeSmallActionChip(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_MUTED);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(5), dp(12), dp(5));
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setBackground(makeChipBackground(false));
        return tv;
    }

    private StateListDrawable makeChipBackground(boolean selected) {
        int baseColor = selected ? COLOR_CHIP_SELECTED : COLOR_CHIP;
        int baseStroke = selected ? COLOR_ACCENT : Color.parseColor("#34343B");

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(selected ? Color.parseColor("#541727") : Color.parseColor("#35353C"));
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(2), Color.WHITE);

        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(Color.parseColor("#471724"));
        pressed.setCornerRadius(dp(12));
        pressed.setStroke(dp(1), COLOR_ACCENT);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(baseColor);
        normal.setCornerRadius(dp(12));
        normal.setStroke(dp(1), baseStroke);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, pressed);
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private GradientDrawable makePill(int color) {
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(color);
        pill.setCornerRadius(dp(999));
        return pill;
    }

    private View makeSpacer(int dpHeight) {
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dpHeight)));
        return spacer;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
