package io.github.gohoski.notpipe;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import io.github.gohoski.notpipe.api.Manager;
import io.github.gohoski.notpipe.config.Config;
import io.github.gohoski.notpipe.config.ConfigManager;
import io.github.gohoski.notpipe.ui.InstanceSection;
import io.github.gohoski.notpipe.watch.WatchActivity;
import io.github.gohoski.notpipe.util.InstancesUpdater;
import io.github.gohoski.notpipe.util.LegacyTask;
import io.github.gohoski.notpipe.watch.WatchLocale;
import io.github.gohoski.notpipe.watch.WatchPrefs;
import io.github.gohoski.notpipe.http.ProxyManager;
import io.github.gohoski.watchplayer.PlayerPrefs;

/**
 * Settings activity for managing API instances and app settings.
 * API instances are added programmatically, general settings are in the layout.
 */
public class SettingsActivity extends WatchActivity implements InstancesUpdater.OnInstancesUpdatedListener {
    private LinearLayout apiInstancesContainer;
    private Button showInstancesButton;
    private CheckBox updateInstancesChk, streamPlaybackChk, convertVideosChk, asyncUriChk;
    private CheckBox fullscreenRotateChk;
    private CheckBox hideShortsRecChk, hideShortsSubsChk;
    private EditText shortLengthEdit;
    private Button clearCacheButton;
    private CheckBox autoClearCacheChk;
    private View autoClearCacheDesc;
    private LinearLayout updateInstancesLayout, convertLayout;
    private EditText instancesUrlEdit;
    private Spinner updateFreqSpinner, playerSpinner, codecSpinner;
    private Spinner qualitySpinner;
    private InstanceSection invidiousSection;
    private InstanceSection ytApiLegacySection;
    private InstanceSection yt2009Section;
    private InstanceSection pipedSection;
    private InstanceSection typetypeSection;

    private ConfigManager configManager;
    private Config config;
    private Context context;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        bindTopBar(R.id.topbar, R.string.settings);

        context = this;
        configManager = ConfigManager.getInstance();
        config = configManager.getConfig();

        apiInstancesContainer = (LinearLayout) findViewById(R.id.apiInstancesContainer);
        showInstancesButton = (Button) findViewById(R.id.show_instances_btn);
        updateInstancesChk = (CheckBox) findViewById(R.id.update_chk);
        updateInstancesLayout = (LinearLayout) findViewById(R.id.update_instances);
        instancesUrlEdit = (EditText) findViewById(R.id.instances_url);
        updateFreqSpinner = (Spinner) findViewById(R.id.update_spinner);
        playerSpinner = (Spinner) findViewById(R.id.player_spinner);
        streamPlaybackChk = (CheckBox) findViewById(R.id.stream_playback_chk);
        qualitySpinner = (Spinner) findViewById(R.id.quality_spinner);
        qualitySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if ("1080p".equals(parent.getItemAtPosition(position))) {
                    new AlertDialog.Builder(context)
                            .setTitle(android.R.string.dialog_alert_title)
                            .setMessage(R.string.experimental_1080)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        codecSpinner = (Spinner) findViewById(R.id.codec_spinner);
        convertVideosChk = (CheckBox) findViewById(R.id.convert_chk);
        convertLayout = (LinearLayout) findViewById(R.id.codec_layout);
        asyncUriChk = (CheckBox) findViewById(R.id.async_uri_chk);
        clearCacheButton = (Button) findViewById(R.id.clear_cache_btn);
        autoClearCacheChk = (CheckBox) findViewById(R.id.auto_clear_cache_chk);
        autoClearCacheDesc = findViewById(R.id.auto_clear_cache_desc);
        fullscreenRotateChk = (CheckBox) findViewById(R.id.fullscreen_rotate_chk);
        hideShortsRecChk = (CheckBox) findViewById(R.id.hide_shorts_rec_chk);
        hideShortsSubsChk = (CheckBox) findViewById(R.id.hide_shorts_subs_chk);
        shortLengthEdit = (EditText) findViewById(R.id.short_length_edit);

        hideShortsRecChk.setChecked(config.isHideShortsRecommendations());
        hideShortsSubsChk.setChecked(config.isHideShortsSubscriptions());
        shortLengthEdit.setText(String.valueOf(config.getShortLengthSeconds()));

        updateInstancesChk.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                updateInstancesLayout.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            }
        });
        convertVideosChk.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked) {
                    convertLayout.setVisibility(View.VISIBLE);
                    setSpinnerSelection(qualitySpinner, "360p");
                    playerSpinner.setSelection(0);
                    qualitySpinner.setEnabled(false);
                } else {
                    convertLayout.setVisibility(View.GONE);
                    qualitySpinner.setEnabled(true);
                    if (NotPipe.SDK < 11) {
                        playerSpinner.setSelection(1);
                    }
                }
            }
        });

        streamPlaybackChk.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                // Cache controls only make sense when videos are actually downloaded
                setCacheControlsVisibility(isChecked ? View.GONE : View.VISIBLE);
            }
        });

        updateInstancesChk.setChecked(config.isUpdateInstancesFromUrl());
        updateInstancesLayout.setVisibility(config.isUpdateInstancesFromUrl() ? View.VISIBLE : View.GONE);
        instancesUrlEdit.setText(config.getInstancesUpdateUrl());
        updateFreqSpinner.setSelection(config.getUpdateFrequency());
        playerSpinner.setSelection(config.isUseExternalPlayer() ? 1 : 0);
        streamPlaybackChk.setChecked(config.isStreamPlayback());
        autoClearCacheChk.setChecked(config.isAutoClearCache());
        setCacheControlsVisibility(config.isStreamPlayback() ? View.GONE : View.VISIBLE);
        setSpinnerSelection(qualitySpinner, config.getPreferredQuality() + "p");
        convertVideosChk.setChecked(config.isConvertVideos());
        codecSpinner.setSelection(config.getConvertCodec());
        asyncUriChk.setChecked(config.isAsyncSetVideoUri());
        fullscreenRotateChk.setChecked(config.isFullscreenRotateLandscape());

        if (config.isConvertVideos()) {
            qualitySpinner.setEnabled(false);
        }

        invidiousSection = new InstanceSection(context, "Invidious", config.getInvidiousInstances());
        yt2009Section = new InstanceSection(context, "yt2009", config.getYt2009Instances());
        pipedSection = new InstanceSection(context, "Piped", config.getPipedInstances());
        typetypeSection = new InstanceSection(context, "TypeType", config.getTypeTypeInstances());
        ytApiLegacySection = new InstanceSection(context, "YtAPILegacy", config.getYtApiLegacyInstances());

        apiInstancesContainer.addView(invidiousSection);
        apiInstancesContainer.addView(yt2009Section);
        apiInstancesContainer.addView(pipedSection);
        apiInstancesContainer.addView(typetypeSection);
        apiInstancesContainer.addView(ytApiLegacySection);

        showInstancesButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showInstancesButton.setVisibility(View.GONE);
                apiInstancesContainer.setVisibility(View.VISIBLE);
            }
        });

        findViewById(R.id.cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(context, MainActivity.class));
                finish();
            }
        });
        findViewById(R.id.ok).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                startActivity(new Intent(context, MainActivity.class));
                finish();
            }
        });
        findViewById(R.id.update_btn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                new InstancesUpdater(context, SettingsActivity.this).updateInstances();
            }
        });
        findViewById(R.id.clear_cache_btn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showClearCacheDialog();
            }
        });

        setupLanguageSection();
        setupWatchUiSection();
        setupPlayerSection();
        setupProxySection();
    }

    /**
     * 语言分区：跟随系统，或锁定某门语言。改动立刻生效，页面会被系统重建。
     */
    private void setupLanguageSection() {
        Spinner languageSpinner = (Spinner) findViewById(R.id.ui_language_spinner);
        if (languageSpinner == null) return;

        String[] labels = new String[WatchLocale.LABELS.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = getString(WatchLocale.LABELS[i]);
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        languageSpinner.setAdapter(adapter);

        final int currentIndex = WatchLocale.currentIndex();
        languageSpinner.setSelection(currentIndex);
        languageSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == currentIndex) return; // 首次回填不触发
                WatchLocale.select(WatchLocale.TAGS[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /**
     * 外观分区：DPI、横向边距、表冠灵敏度、圆屏留边，全部写到哔哩终端那套 SharedPreferences 里。
     * 这些项由 BaseActivity / WatchList / setRound 读取，改完重进页面即可看到效果。
     */
    private void setupWatchUiSection() {
        final Spinner densitySpinner = (Spinner) findViewById(R.id.ui_density_spinner);
        final Spinner paddingSpinner = (Spinner) findViewById(R.id.ui_padding_spinner);
        final Spinner rotarySpinner = (Spinner) findViewById(R.id.ui_rotary_spinner);
        final CheckBox roundChk = (CheckBox) findViewById(R.id.ui_round_chk);

        final int[] densities = new int[] { -1, 160, 200, 240, 280 };
        final String[] densityLabels = new String[] {
                getString(R.string.watch_ui_auto), "160", "200", "240", "280"
        };
        final int[] paddings = new int[] { 0, 3, 5, 8 };
        final String[] paddingLabels = new String[] { "0%", "3%", "5%", "8%" };
        final float[] rotaryMultiples = new float[] { 0f, 2f, 3f, 5f };
        final String[] rotaryLabels = new String[] {
                getString(R.string.watch_ui_off), "2x", "3x", "5x"
        };

        if (densitySpinner != null) {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, densityLabels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            densitySpinner.setAdapter(adapter);
            int cur = WatchPrefs.getInt(WatchPrefs.KEY_DENSITY, -1);
            int idx = 0;
            for (int i = 0; i < densities.length; i++) if (densities[i] == cur) idx = i;
            densitySpinner.setSelection(idx, false);
            densitySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    WatchPrefs.setInt(WatchPrefs.KEY_DENSITY, densities[position]);
                    Toast.makeText(context, R.string.watch_ui_restart, Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {
                }
            });
        }

        if (paddingSpinner != null) {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, paddingLabels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            paddingSpinner.setAdapter(adapter);
            int cur = WatchPrefs.getInt(WatchPrefs.KEY_PADDING_X, 0);
            int idx = 0;
            for (int i = 0; i < paddings.length; i++) if (paddings[i] == cur) idx = i;
            paddingSpinner.setSelection(idx, false);
            paddingSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    WatchPrefs.setInt(WatchPrefs.KEY_PADDING_X, paddings[position]);
                    WatchPrefs.setInt(WatchPrefs.KEY_PADDING_Y, paddings[position] / 2);
                    Toast.makeText(context, R.string.watch_ui_restart, Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {
                }
            });
        }

        if (rotarySpinner != null) {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, rotaryLabels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            rotarySpinner.setAdapter(adapter);
            float cur = WatchPrefs.crownStep();
            int idx = 2;
            for (int i = 0; i < rotaryMultiples.length; i++) {
                if (Math.abs(rotaryMultiples[i] - cur) < 0.01f) idx = i;
            }
            rotarySpinner.setSelection(idx, false);
            rotarySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    WatchPrefs.setFloat(WatchPrefs.KEY_CROWN_STEP, rotaryMultiples[position]);
                    /* 表冠开关由 crown_step > 0 表示，无需单独存 */
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {
                }
            });
        }

        if (roundChk != null) {
            roundChk.setChecked(WatchPrefs.isRoundScreen());
            roundChk.setOnCheckedChangeListener((buttonView, isChecked) -> {
                WatchPrefs.setBool(WatchPrefs.KEY_ROUND, isChecked);
                // 同步给手表 UI 库：圆屏留白与下巴留白都按库的规则走
                org.uikit.UikitConfig.setScreenShape(context,
                        isChecked ? org.uikit.UikitConfig.SHAPE_ROUND : org.uikit.UikitConfig.SHAPE_AUTO);
                org.uikit.UikitConfig.setChinPaddingEnabled(context, isChecked);
                Toast.makeText(context, R.string.watch_ui_restart, Toast.LENGTH_SHORT).show();
            });
        }
    }

    /**
     * 代理分区：一个开关 + 服务器 + 端口，改完立刻写进 {@code notpipe_proxy} 偏好。
     *
     * <p>不用等"保存"：这三个值由 {@code ProxyManager} 每次发请求时现读，
     * 所以改完下一次请求就走了代理，播放则从下一支视频开始。
     */
    private void setupProxySection() {
        final CheckBox enabledChk = (CheckBox) findViewById(R.id.proxy_enabled_chk);
        final EditText hostEdit = (EditText) findViewById(R.id.proxy_host_edit);
        final EditText portEdit = (EditText) findViewById(R.id.proxy_port_edit);
        if (enabledChk == null || hostEdit == null || portEdit == null) return;

        enabledChk.setChecked(ProxyManager.isEnabled(context));
        hostEdit.setText(ProxyManager.getRawHost(context));
        portEdit.setText(String.valueOf(ProxyManager.getPort(context)));

        final Runnable persist = new Runnable() {
            @Override
            public void run() {
                int port = ProxyManager.DEFAULT_PORT;
                try {
                    String text = portEdit.getText().toString().trim();
                    if (text.length() > 0) port = Integer.parseInt(text);
                } catch (NumberFormatException ignored) {
                }
                ProxyManager.save(context, enabledChk.isChecked(),
                        hostEdit.getText().toString(), port);
            }
        };

        enabledChk.setOnCheckedChangeListener((buttonView, isChecked) -> persist.run());

        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                persist.run();
            }
        };
        hostEdit.addTextChangedListener(watcher);
        portEdit.addTextChangedListener(watcher);
    }

    /**
     * 播放器分区：照哔哩终端「设置 → 播放器」搬过来的那几项，写到播放器库自己的偏好里
     * （{@code watchplayer} 这个 SharedPreferences），播放页下次打开就按新设置走。
     */
    private void setupPlayerSection() {
        final Spinner decodeSpinner = (Spinner) findViewById(R.id.player_decode_spinner);
        final Spinner displaySpinner = (Spinner) findViewById(R.id.player_display_spinner);
        final CheckBox audioCodecChk = (CheckBox) findViewById(R.id.player_audio_codec_chk);
        final CheckBox audioOnlyChk = (CheckBox) findViewById(R.id.player_audio_only_chk);
        final CheckBox backgroundChk = (CheckBox) findViewById(R.id.player_background_chk);
        final CheckBox loopChk = (CheckBox) findViewById(R.id.player_loop_chk);
        final CheckBox longClickChk = (CheckBox) findViewById(R.id.player_long_click_chk);
        final CheckBox scaleChk = (CheckBox) findViewById(R.id.player_scale_chk);
        final CheckBox doubleMoveChk = (CheckBox) findViewById(R.id.player_double_move_chk);

        // 解码方式：0=硬件（MediaCodec），1=软件（FFmpeg）
        if (decodeSpinner != null) {
            String[] labels = new String[] {
                    getString(R.string.player_decode_hw), getString(R.string.player_decode_sw)
            };
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            decodeSpinner.setAdapter(adapter);
            decodeSpinner.setSelection(PlayerPrefs.isHardwareDecode(context) ? 0 : 1, false);
            decodeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    PlayerPrefs.setHardwareDecode(context, position == 0);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        // 显示方式：自动 / 强制 Texture / 强制 Surface
        if (displaySpinner != null) {
            final String[] modes = new String[] {
                    PlayerPrefs.DISPLAY_AUTO, PlayerPrefs.DISPLAY_TEXTURE, PlayerPrefs.DISPLAY_SURFACE
            };
            String[] labels = new String[] {
                    getString(R.string.player_display_auto),
                    getString(R.string.player_display_texture),
                    getString(R.string.player_display_surface)
            };
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                    android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            displaySpinner.setAdapter(adapter);
            String current = PlayerPrefs.getDisplayMode(context);
            int idx = 0;
            for (int i = 0; i < modes.length; i++) if (modes[i].equals(current)) idx = i;
            displaySpinner.setSelection(idx, false);
            displaySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    PlayerPrefs.setDisplayMode(context, modes[position]);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }

        if (audioCodecChk != null) {
            audioCodecChk.setChecked(PlayerPrefs.isAudioCodecEnabled(context));
            audioCodecChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setAudioCodecEnabled(context, isChecked));
        }
        if (audioOnlyChk != null) {
            audioOnlyChk.setChecked(PlayerPrefs.isAudioOnlyDefault(context));
            audioOnlyChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setAudioOnlyDefault(context, isChecked));
        }
        if (backgroundChk != null) {
            backgroundChk.setChecked(PlayerPrefs.isBackgroundPlay(context));
            backgroundChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setBackgroundPlay(context, isChecked));
        }
        if (loopChk != null) {
            loopChk.setChecked(PlayerPrefs.isLoopEnabled(context));
            loopChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setLoopEnabled(context, isChecked));
        }
        if (longClickChk != null) {
            longClickChk.setChecked(PlayerPrefs.isLongClickSpeed(context));
            longClickChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setLongClickSpeed(context, isChecked));
        }
        if (scaleChk != null) {
            scaleChk.setChecked(PlayerPrefs.isScaleEnabled(context));
            scaleChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setScaleEnabled(context, isChecked));
        }
        if (doubleMoveChk != null) {
            doubleMoveChk.setChecked(PlayerPrefs.isDoubleMoveEnabled(context));
            doubleMoveChk.setOnCheckedChangeListener((buttonView, isChecked) ->
                    PlayerPrefs.setDoubleMoveEnabled(context, isChecked));
        }
    }

    /**
     * Confirms and deletes all cached videos from external and internal storage.
     */
    private void showClearCacheDialog() {
        long used = VideoStorage.getUsedBytes(context);
        if (used <= 0) {
            Toast.makeText(context, R.string.clear_cache_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(context)
                .setTitle(R.string.clear_video_cache)
                .setMessage(getString(R.string.clear_cache_confirm, formatSize(used)))
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        clearVideoCache();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void clearVideoCache() {
        new LegacyTask<Void, Void, Long>() {
            @Override
            protected Long doInBackground(Void... params) {
                return VideoStorage.clearAll(context);
            }

            @Override
            protected void onPostExecute(Long freed) {
                long bytes = freed != null ? freed : 0;
                if (bytes <= 0) {
                    Toast.makeText(context, R.string.clear_cache_empty, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(context, getString(R.string.clear_cache_done, formatSize(bytes)), Toast.LENGTH_SHORT).show();
                }
            }
        }.execute();
    }

    private String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format("%d KB", bytes / 1024L);
    }

    private void setCacheControlsVisibility(int visibility) {
        clearCacheButton.setVisibility(visibility);
        autoClearCacheChk.setVisibility(visibility);
        autoClearCacheDesc.setVisibility(visibility);
    }

    private void saveSettings() {
        config.setUpdateInstancesFromUrl(updateInstancesChk.isChecked());
        config.setInstancesUpdateUrl(instancesUrlEdit.getText().toString().trim());
        config.setUpdateFrequency(updateFreqSpinner.getSelectedItemPosition());
        config.setUseExternalPlayer(playerSpinner.getSelectedItemPosition() == 1);
        config.setStreamPlayback(streamPlaybackChk.isChecked());
        config.setPreferredQuality(((String) qualitySpinner.getSelectedItem()).replace("p", ""));
        config.setConvertVideos(convertVideosChk.isChecked());
        config.setConvertCodec(codecSpinner.getSelectedItemPosition());
        config.setAsyncSetVideoUri(asyncUriChk.isChecked());
        config.setFullscreenRotateLandscape(fullscreenRotateChk.isChecked());
        config.setHideShortsRecommendations(hideShortsRecChk.isChecked());
        config.setHideShortsSubscriptions(hideShortsSubsChk.isChecked());
        config.setAutoClearCache(autoClearCacheChk.isChecked());
        int shortLength = 90;
        try {
            shortLength = Integer.parseInt(shortLengthEdit.getText().toString().trim());
        } catch (Exception ignored) {}
        config.setShortLengthSeconds(shortLength);

        config.setInvidiousInstances(invidiousSection.getInstances());
        config.setYt2009Instances(yt2009Section.getInstances());
        config.setPipedInstances(pipedSection.getInstances());
        config.setTypeTypeInstances(typetypeSection.getInstances());
        config.setYtApiLegacyInstances(ytApiLegacySection.getInstances());

        configManager.saveConfig(config);
        Manager.getInstance().reloadInstances();
    }

    private void setSpinnerSelection(Spinner spinner, String value) {
        for (int i = 0; i < spinner.getCount(); i++) {
            if (spinner.getItemAtPosition(i).toString().equals(value)) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    @Override
    public void onInstancesUpdated() {
        config = configManager.getConfig();
        invidiousSection.setInstances(config.getInvidiousInstances());
        yt2009Section.setInstances(config.getYt2009Instances());
        pipedSection.setInstances(config.getPipedInstances());
        typetypeSection.setInstances(config.getTypeTypeInstances());
        ytApiLegacySection.setInstances(config.getYtApiLegacyInstances());
        Toast.makeText(this, R.string.ins_upd, Toast.LENGTH_SHORT).show();
    }
}
