package io.github.gohoski.notpipe.settings;

import android.os.Bundle;
import android.widget.CompoundButton;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.http.ProxyManager;

/**
 * 代理：一个开关 + 服务器 + 端口。
 *
 * <p>和哔哩终端一样"改完即生效"——这三个值由 {@code ProxyManager} 每次发请求时现读，
 * 所以不需要保存按钮，下一次请求（含封面图、播放取流）就走新代理。
 * 服务器与端口用 UI 库的全屏输入页（{@code UikitFullInputActivity}），手表上键盘更好按。
 */
public class ProxySettingsActivity extends SettingsListPage {

    private static final int REQ_HOST = 9101;
    private static final int REQ_PORT = 9102;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bindTopBar(R.id.topbar, R.string.proxy_section);
    }

    @Override
    protected void build() {
        addSection(getString(R.string.proxy_section));

        addSwitch(getString(R.string.proxy_enable), getString(R.string.proxy_hint),
                ProxyManager.isEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        ProxyManager.save(ProxySettingsActivity.this, checked,
                                ProxyManager.getRawHost(ProxySettingsActivity.this),
                                ProxyManager.getPort(ProxySettingsActivity.this));
                        toast(R.string.settings_saved);
                    }
                });

        addAction(getString(R.string.proxy_host), ProxyManager.getRawHost(this), new Runnable() {
            @Override
            public void run() {
                org.uikit.UikitFullInputActivity.show(ProxySettingsActivity.this,
                        getString(R.string.proxy_host), ProxyManager.getRawHost(ProxySettingsActivity.this),
                        getString(R.string.proxy_host_hint), REQ_HOST);
            }
        });

        addAction(getString(R.string.proxy_port), String.valueOf(ProxyManager.getPort(this)), new Runnable() {
            @Override
            public void run() {
                org.uikit.UikitFullInputActivity.show(ProxySettingsActivity.this,
                        getString(R.string.proxy_port), String.valueOf(ProxyManager.getPort(ProxySettingsActivity.this)),
                        "8080", REQ_PORT);
            }
        });

        addText(getString(R.string.proxy_hint));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (data == null) return;
        String text = data.getStringExtra(org.uikit.UikitFullInputActivity.EXTRA_RESULT_TEXT);
        if (text == null || text.trim().length() == 0) return;

        if (requestCode == REQ_HOST) {
            ProxyManager.save(this, ProxyManager.isEnabled(this), text.trim(),
                    ProxyManager.getPort(this));
            toast(R.string.settings_saved);
            recreate();
        } else if (requestCode == REQ_PORT) {
            int port = ProxyManager.DEFAULT_PORT;
            try {
                port = Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
            }
            ProxyManager.save(this, ProxyManager.isEnabled(this),
                    ProxyManager.getRawHost(this), port);
            toast(R.string.settings_saved);
            recreate();
        }
    }
}
