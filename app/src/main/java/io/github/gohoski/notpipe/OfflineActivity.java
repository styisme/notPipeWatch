package io.github.gohoski.notpipe;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.gohoski.notpipe.offline.OfflineCache;
import io.github.gohoski.notpipe.offline.OfflineItem;
import io.github.gohoski.notpipe.ui.watch.WatchList;
import io.github.gohoski.notpipe.watch.WatchActivity;
import io.github.gohoski.notpipe.watch.WatchMenuView;

/**
 * 离线缓存列表。
 *
 * <p>对应哔哩终端的"缓存"页：进去能看到所有已下好的视频，点一下直接本地播放（不联网、不重新解析地址），
 * 长按删单条，右上角菜单删全部。空态给一句提示，避免一进来看见白屏以为坏了。
 */
public class OfflineActivity extends WatchActivity {

    private WatchList listView;
    private TextView emptyText;
    private TextView summary;

    private final List<OfflineItem> items = new ArrayList<OfflineItem>();
    private OfflineAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_offline);

        setPageTitle(R.string.offline_cache);

        listView = (WatchList) findViewById(R.id.offlineList);
        emptyText = (TextView) findViewById(R.id.emptyText);
        summary = (TextView) findViewById(R.id.offlineSummary);

        adapter = new OfflineAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                play(position);
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                confirmDelete(position);
                return true;
            }
        });

        bindMenu(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu(getString(R.string.offline_cache),
                        new String[] {getString(R.string.offline_delete_all)},
                        -1,
                        new WatchMenuView.OnMenuSelectedListener() {
                            @Override
                            public void onMenuSelected(int index) {
                                confirmDeleteAll();
                            }
                        });
            }
        });

        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items.clear();
        items.addAll(OfflineCache.list(this));
        adapter.notifyDataSetChanged();

        boolean empty = items.isEmpty();
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);

        long total = 0L;
        for (OfflineItem item : items) total += item.size;
        if (empty) {
            summary.setText("");
        } else {
            summary.setText(String.format(Locale.getDefault(),
                    getString(R.string.offline_summary), items.size(), formatSize(total)));
        }
    }

    private void play(int position) {
        if (position < 0 || position >= items.size()) return;
        OfflineItem item = items.get(position);
        File file = OfflineCache.fileFor(this, item.id);
        if (!file.exists() || file.length() == 0) {
            Toast.makeText(this, R.string.offline_file_missing, Toast.LENGTH_SHORT).show();
            reload();
            return;
        }

        // 界面缩放跟着设置的档位走，离线播放页也一样
        io.github.gohoski.watchplayer.PlayerUi.setDensityDpi(
                io.github.gohoski.notpipe.watch.WatchPrefs.getInt(
                        io.github.gohoski.notpipe.watch.WatchPrefs.KEY_DENSITY, -1));
        Intent intent = new Intent(this, io.github.gohoski.watchplayer.PlayerActivity.class);
        intent.putExtra(io.github.gohoski.watchplayer.PlayerActivity.EXTRA_URL, file.getAbsolutePath());
        intent.putExtra(io.github.gohoski.watchplayer.PlayerActivity.EXTRA_ID, item.id);
        intent.putExtra(io.github.gohoski.watchplayer.PlayerActivity.EXTRA_TITLE, item.title);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.fetch_video_url_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDelete(final int position) {
        if (position < 0 || position >= items.size()) return;
        final OfflineItem item = items.get(position);
        new AlertDialog.Builder(this)
                .setTitle(item.title)
                .setMessage(R.string.offline_delete_confirm)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        OfflineCache.remove(OfflineActivity.this, item.id);
                        reload();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmDeleteAll() {
        if (items.isEmpty()) {
            Toast.makeText(this, R.string.offline_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(String.format(Locale.getDefault(),
                        getString(R.string.offline_delete_all_confirm), items.size()))
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        OfflineCache.removeAll(OfflineActivity.this);
                        reload();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 字节数转成人能读的大小，规则跟设置页的缓存统计一致。 */
    static String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.getDefault(), "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.getDefault(), "%.1f MB", mb);
        return String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0);
    }

    private class OfflineAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = getLayoutInflater().inflate(R.layout.item_offline, parent, false);
            }
            OfflineItem item = items.get(position);

            TextView title = (TextView) view.findViewById(R.id.offline_title);
            TextView sub = (TextView) view.findViewById(R.id.offline_sub);
            title.setText(item.title);

            StringBuilder sb = new StringBuilder();
            if (item.channel != null && item.channel.length() > 0) {
                sb.append(item.channel).append(" · ");
            }
            sb.append(formatSize(item.size));
            if (item.lengthMs > 0) {
                sb.append(" · ").append(Utils.formatDuration(item.lengthMs / 1000));
            }
            sub.setText(sb.toString());
            return view;
        }
    }
}
