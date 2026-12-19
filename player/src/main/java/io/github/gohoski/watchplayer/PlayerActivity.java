package io.github.gohoski.watchplayer;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;
import android.widget.VideoView;

/**
 * 全屏播放页：进来直接放，出去带回当前进度。
 *
 * <p>调用方只要传 URL（http/https/content/file 都行）和可选的起始位置：
 * <pre>
 * Intent intent = new Intent(context, PlayerActivity.class);
 * intent.putExtra(PlayerActivity.EXTRA_URL, playableUrl);
 * intent.putExtra(PlayerActivity.EXTRA_POSITION, positionMs);
 * startActivityForResult(intent, REQUEST_PLAYER);
 * // onActivityResult 里用 PlayerActivity.readPosition(data) 拿退出时的进度
 * </pre>
 *
 * <p>按键：返回键、菜单键、表冠主键（KEYCODE 285）都直接退出；表冠转动 = 前后 5 秒。
 */
public class PlayerActivity extends Activity implements PlayerControls.Listener {

    /** 要播放的地址：http(s) / content / file。 */
    public static final String EXTRA_URL = "io.github.gohoski.watchplayer.URL";
    /** 标题，可选，目前不显示，留给调用方在转场时用。 */
    public static final String EXTRA_TITLE = "io.github.gohoski.watchplayer.TITLE";
    /** 视频 id，可选，仅透传。 */
    public static final String EXTRA_ID = "io.github.gohoski.watchplayer.ID";
    /** 起始进度（毫秒），默认 0。 */
    public static final String EXTRA_POSITION = "io.github.gohoski.watchplayer.POSITION";

    /** 返回结果里的进度（毫秒）。 */
    public static final String RESULT_POSITION = "io.github.gohoski.watchplayer.RESULT_POSITION";

    private static final int CROWN_STEP_MS = 5000;

    private VideoView video;
    private PlayerControls controls;
    private ProgressBar loading;
    private int startPosition;
    private boolean finished;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        video = new VideoView(this);
        root.addView(video, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        loading = new ProgressBar(this);
        FrameLayout.LayoutParams loadingLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        loadingLp.gravity = Gravity.CENTER;
        root.addView(loading, loadingLp);

        controls = new PlayerControls(this, video);
        root.addView(controls, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        controls.setListener(this);

        setContentView(root);
        hideSystemUi();

        startPosition = getIntent().getIntExtra(EXTRA_POSITION, 0);
        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url == null || url.length() == 0) {
            finish();
            return;
        }

        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                if (loading != null) loading.setVisibility(View.GONE);
                if (startPosition > 0) {
                    video.seekTo(startPosition);
                    startPosition = 0;
                }
                video.start();
                controls.onPrepared(mp);
            }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                finishWithPosition(video.getDuration());
            }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                Toast.makeText(PlayerActivity.this, R.string.wp_error, Toast.LENGTH_LONG).show();
                finishWithPosition(controls == null ? 0 : controls.currentPosition());
                return true;
            }
        });

        try {
            video.setVideoURI(Uri.parse(url));
        } catch (Exception e) {
            Toast.makeText(this, R.string.wp_error, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void onPause() {
        super.onPause();
        if (video != null && video.isPlaying()) video.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (controls != null) controls.release();
        if (video != null) {
            try {
                video.stopPlayback();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        hideSystemUi();
    }

    // ------------------------------------------------------------------ 按键 / 表冠

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_MENU
                || keyCode == KeyEvent.KEYCODE_ESCAPE
                || keyCode == 285) {
            finishWithPosition(controls == null ? 0 : controls.currentPosition());
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (Build.VERSION.SDK_INT >= 18 && event.getAction() == MotionEvent.ACTION_SCROLL) {
            boolean rotary = false;
            try {
                rotary = event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER);
            } catch (Exception ignored) {
            }
            if (rotary && controls != null) {
                float axis = event.getAxisValue(MotionEvent.AXIS_SCROLL);
                if (axis != 0f) {
                    controls.seekBy(axis > 0 ? CROWN_STEP_MS : -CROWN_STEP_MS);
                    return true;
                }
            }
        }
        return super.onGenericMotionEvent(event);
    }

    // ------------------------------------------------------------------ 回调

    @Override
    public void onPlayStateChanged(boolean playing) {
        // 控制层自己已经处理了按钮状态，这里留给宿主扩展
    }

    @Override
    public void onCloseRequested() {
        finishWithPosition(controls == null ? 0 : controls.currentPosition());
    }

    // ------------------------------------------------------------------ 工具

    /** 退出并把当前进度带回给调用方。 */
    private void finishWithPosition(int position) {
        if (finished) return;
        finished = true;
        Intent data = new Intent();
        data.putExtra(RESULT_POSITION, Math.max(position, 0));
        setResult(RESULT_OK, data);
        finish();
    }

    /** 调用方在 onActivityResult 里读退出进度，没有就返回 -1。 */
    public static int readPosition(Intent data) {
        if (data == null) return -1;
        return data.getIntExtra(RESULT_POSITION, -1);
    }

    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT < 16) return;
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= 19) {
            flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }
}
