package io.github.gohoski.notpipe.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Spinner;

import java.util.List;

import io.github.gohoski.notpipe.NotPipe;
import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.api.Manager;
import io.github.gohoski.notpipe.config.Config;
import io.github.gohoski.notpipe.config.ConfigManager;
import io.github.gohoski.notpipe.ui.InstanceSection;
import io.github.gohoski.notpipe.util.InstancesUpdater;

/**
 * 取流与实例：画质、内置/外置播放器、转码、流式播放、异步设置 URI、短片阈值、
 * 自动清缓存、实例清单更新，以及各后端的实例列表。
 *
 * <p>这一页对应哔哩终端「设置 → 播放与网络」那层：前半是"怎么取流"，
 * 后半是"从哪些实例取"。实例行沿用原来的 {@link InstanceSection}（增删改逻辑在里面），
 * 外面的壳换成 uikit 列表，和别的设置页一致。
 */
public class StreamSettingsActivity extends SettingsListPage implements InstancesUpdater.OnInstancesUpdatedListener {

    private static final String[] QUALITIES = new String[] { "360p", "480p", "720p", "1080p" };

    private Config config;
    private ConfigManager configManager;

    private InstanceSection invidiousSection, yt2009Section, pipedSection, typetypeSection, ytApiLegacySection;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bindTopBar(R.id.topbar, R.string.settings_stream);
        configManager = ConfigManager.getInstance();
        config = configManager.getConfig();
    }

    @Override
    protected void build() {
        // ---------------- 画质与解码
        addSection(getString(R.string.settings_group_stream));

        int qIndex = 0;
        for (int i = 0; i < QUALITIES.length; i++) {
            if (QUALITIES[i].startsWith(config.getPreferredQuality())) qIndex = i;
        }
        addChoice(getString(R.string.video_quality), QUALITIES, qIndex, new OnChoiceListener() {
            @Override
            public void onChoice(int index) {
                config.setPreferredQuality(QUALITIES[index].replace("p", ""));
                persist();
                if ("1080p".equals(QUALITIES[index])) toast(R.string.experimental_1080);
                else toast(R.string.settings_saved);
            }
        });

        addSwitch(getString(R.string.stream_playback), getString(R.string.stream_playback_desc),
                config.isStreamPlayback(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setStreamPlayback(checked);
                        persist();
                    }
                });

        addSwitch(getString(R.string.use_external_player), getString(R.string.use_external_player_desc),
                config.isUseExternalPlayer(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setUseExternalPlayer(checked);
                        persist();
                    }
                });

        addSwitch(getString(R.string.convert_videos), getString(R.string.convert_videos_desc),
                config.isConvertVideos(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setConvertVideos(checked);
                        persist();
                    }
                });

        addSwitch(getString(R.string.async_uri), getString(R.string.async_uri_),
                config.isAsyncSetVideoUri(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setAsyncSetVideoUri(checked);
                        persist();
                    }
                });

        addSwitch(getString(R.string.fullscreen_rotate), getString(R.string.fullscreen_rotate_desc),
                config.isFullscreenRotateLandscape(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setFullscreenRotateLandscape(checked);
                        persist();
                    }
                });

        // ---------------- 短视频过滤
        addSection(getString(R.string.settings_group_shorts));

        addSwitch(getString(R.string.hide_shorts_recommendations), null,
                config.isHideShortsRecommendations(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setHideShortsRecommendations(checked);
                        persist();
                    }
                });

        addSwitch(getString(R.string.hide_shorts_subscriptions), null,
                config.isHideShortsSubscriptions(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setHideShortsSubscriptions(checked);
                        persist();
                    }
                });

        // 短片阈值：输入 30 / 60 / 90 / 120 秒
        final String[] shortLabels = new String[] { "30 s", "60 s", "90 s", "120 s" };
        final int[] shortValues = new int[] { 30, 60, 90, 120 };
        int sIndex = 2;
        for (int i = 0; i < shortValues.length; i++) {
            if (shortValues[i] == config.getShortLengthSeconds()) sIndex = i;
        }
        addChoice(getString(R.string.hide_shorts_length), shortLabels, sIndex, new OnChoiceListener() {
            @Override
            public void onChoice(int index) {
                config.setShortLengthSeconds(shortValues[index]);
                persist();
                toast(R.string.settings_saved);
                recreate();
            }
        });

        // ---------------- 实例
        addSection(getString(R.string.settings_group_instances));

        addSwitch(getString(R.string.update_instances_url), null,
                config.isUpdateInstancesFromUrl(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        config.setUpdateInstancesFromUrl(checked);
                        persist();
                    }
                });

        addAction(getString(R.string.update), getString(R.string.update_instances_now_desc),
                new Runnable() {
                    @Override
                    public void run() {
                        new InstancesUpdater(StreamSettingsActivity.this,
                                StreamSettingsActivity.this).updateInstances();
                    }
                });

        addSection(getString(R.string.settings_group_instance_list));

        invidiousSection = new InstanceSection(this, "Invidious", config.getInvidiousInstances());
        yt2009Section = new InstanceSection(this, "yt2009", config.getYt2009Instances());
        pipedSection = new InstanceSection(this, "Piped", config.getPipedInstances());
        typetypeSection = new InstanceSection(this, "TypeType", config.getTypeTypeInstances());
        ytApiLegacySection = new InstanceSection(this, "YtAPILegacy", config.getYtApiLegacyInstances());

        column.addView(invidiousSection);
        column.addView(yt2009Section);
        column.addView(pipedSection);
        column.addView(typetypeSection);
        column.addView(ytApiLegacySection);
    }

    /** 每改一项就落盘，并让取流管理器重载实例（跟哔哩终端一样"改完即生效"）。 */
    private void persist() {
        config.setInvidiousInstances(invidiousSection != null
                ? invidiousSection.getInstances() : config.getInvidiousInstances());
        config.setYt2009Instances(yt2009Section != null
                ? yt2009Section.getInstances() : config.getYt2009Instances());
        config.setPipedInstances(pipedSection != null
                ? pipedSection.getInstances() : config.getPipedInstances());
        config.setTypeTypeInstances(typetypeSection != null
                ? typetypeSection.getInstances() : config.getTypeTypeInstances());
        config.setYtApiLegacyInstances(ytApiLegacySection != null
                ? ytApiLegacySection.getInstances() : config.getYtApiLegacyInstances());
        configManager.saveConfig(config);
        Manager.getInstance().reloadInstances();
    }

    @Override
    public void onInstancesUpdated() {
        config = configManager.getConfig();
        if (invidiousSection != null) invidiousSection.setInstances(config.getInvidiousInstances());
        if (yt2009Section != null) yt2009Section.setInstances(config.getYt2009Instances());
        if (pipedSection != null) pipedSection.setInstances(config.getPipedInstances());
        if (typetypeSection != null) typetypeSection.setInstances(config.getTypeTypeInstances());
        if (ytApiLegacySection != null) ytApiLegacySection.setInstances(config.getYtApiLegacyInstances());
        toast(R.string.ins_upd);
    }
}
