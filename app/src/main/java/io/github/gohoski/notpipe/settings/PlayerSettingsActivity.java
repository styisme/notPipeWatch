package io.github.gohoski.notpipe.settings;

import android.os.Bundle;
import android.widget.CompoundButton;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.watchplayer.PlayerPrefs;

/**
 * 播放器设置：整段照哔哩终端「设置 → 播放器」搬过来，写到播放器库自己的偏好里。
 *
 * <p>分三组：解码与显示（选一个值）、音频（开关）、手势（开关）。
 * 所有项改完立刻落盘，播放页下次打开就按新设置走，不需要"保存"。
 */
public class PlayerSettingsActivity extends SettingsListPage {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bindTopBar(R.id.topbar, R.string.player_section);
    }

    @Override
    protected void build() {
        // ---------------- 解码与显示
        addSection(getString(R.string.settings_group_player_picture));

        final String[] decodeLabels = new String[] {
                getString(R.string.player_decode_hw), getString(R.string.player_decode_sw)
        };
        addChoice(getString(R.string.player_decode), decodeLabels,
                PlayerPrefs.isHardwareDecode(this) ? 0 : 1, new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        PlayerPrefs.setHardwareDecode(PlayerSettingsActivity.this, index == 0);
                        toast(R.string.settings_saved);
                        recreate();
                    }
                });

        final String[] displayLabels = new String[] {
                getString(R.string.player_display_auto),
                getString(R.string.player_display_texture),
                getString(R.string.player_display_surface)
        };
        final String[] displayModes = new String[] {
                PlayerPrefs.DISPLAY_AUTO, PlayerPrefs.DISPLAY_TEXTURE, PlayerPrefs.DISPLAY_SURFACE
        };
        String current = PlayerPrefs.getDisplayMode(this);
        int displayIndex = 0;
        for (int i = 0; i < displayModes.length; i++) if (displayModes[i].equals(current)) displayIndex = i;
        addChoice(getString(R.string.player_display), displayLabels, displayIndex,
                new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        PlayerPrefs.setDisplayMode(PlayerSettingsActivity.this, displayModes[index]);
                        toast(R.string.settings_saved);
                        recreate();
                    }
                });

        // ---------------- 音频
        addSection(getString(R.string.settings_group_player_audio));

        addSwitch(getString(R.string.player_audio_codec), null,
                PlayerPrefs.isAudioCodecEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setAudioCodecEnabled(PlayerSettingsActivity.this, checked);
                    }
                });

        addSwitch(getString(R.string.player_audio_only), null,
                PlayerPrefs.isAudioOnlyDefault(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setAudioOnlyDefault(PlayerSettingsActivity.this, checked);
                    }
                });

        addSwitch(getString(R.string.player_background), null,
                PlayerPrefs.isBackgroundPlay(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setBackgroundPlay(PlayerSettingsActivity.this, checked);
                    }
                });

        // ---------------- 手势与播放
        addSection(getString(R.string.settings_group_player_gesture));

        addSwitch(getString(R.string.player_loop), null,
                PlayerPrefs.isLoopEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setLoopEnabled(PlayerSettingsActivity.this, checked);
                    }
                });

        addSwitch(getString(R.string.player_long_click), null,
                PlayerPrefs.isLongClickSpeed(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setLongClickSpeed(PlayerSettingsActivity.this, checked);
                    }
                });

        addSwitch(getString(R.string.player_scale), null,
                PlayerPrefs.isScaleEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setScaleEnabled(PlayerSettingsActivity.this, checked);
                    }
                });

        addSwitch(getString(R.string.player_double_move), null,
                PlayerPrefs.isDoubleMoveEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        PlayerPrefs.setDoubleMoveEnabled(PlayerSettingsActivity.this, checked);
                    }
                });
    }
}
