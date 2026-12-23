package io.github.gohoski.notpipe;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.AutoCompleteTextView;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.PopupMenu;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import io.github.gohoski.notpipe.api.Auth;
import io.github.gohoski.notpipe.api.ChannelApi;
import io.github.gohoski.notpipe.api.Manager;
import io.github.gohoski.notpipe.api.Metadata;
import io.github.gohoski.notpipe.auth.AuthManager;
import io.github.gohoski.notpipe.config.Config;
import io.github.gohoski.notpipe.config.ConfigManager;
import io.github.gohoski.notpipe.data.Account;
import io.github.gohoski.notpipe.data.ChannelInfo;
import io.github.gohoski.notpipe.data.VideoInfo;
import io.github.gohoski.notpipe.ui.AutoCompleteAdapter;
import io.github.gohoski.notpipe.ui.VideoAdapter;
import io.github.gohoski.notpipe.watch.WatchActivity;
import io.github.gohoski.notpipe.watch.WatchMenuView;
import io.github.gohoski.notpipe.ui.watch.WatchUi;
import io.github.gohoski.notpipe.util.ChannelIconResolver;
import io.github.gohoski.notpipe.util.ImageLoader;
import io.github.gohoski.notpipe.util.InstancesUpdater;
import io.github.gohoski.notpipe.util.LegacyTask;
import io.github.gohoski.notpipe.util.SearchKeyboard;

public class MainActivity extends WatchActivity implements InstancesUpdater.OnInstancesUpdatedListener {
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_IS_SEARCH_MODE = "is_search_mode";
    private static final String STATE_IS_RECOMMENDATIONS = "is_recommendations";
    private static final int REQUEST_LOGIN = 1001;
    private static final long CACHE_CLEAR_INTERVAL = 24L * 60L * 60L * 1000L;
    private static final long CACHE_MAX_AGE = 24L * 60L * 60L * 1000L;
    private static final int MAX_HISTORY_STRIP_ITEMS = 25;

    private VideoAdapter adapter;
    private List<VideoInfo> videos;
    private AutoCompleteTextView searchQuery;
    private AbsListView listView;
    private Context context;
    private PopupMenu tvMenu;
    private Metadata metadata;
    private AutoCompleteAdapter autoCompleteAdapter;
    private Config config = ConfigManager.getInstance().getConfig();
    private boolean isSearchMode = false;
    private boolean isRecommendations = false;
    private boolean isDestroyedFlag = false;

    private TextView meStatus;
    private View meChannelRow;
    private ImageView meChannelIcon;
    private TextView meChannelTitle;
    private View meChannelLoading;
    private View meLoginBtn;
    private View meLogoutBtn;
    private TextView meHistoryTitle;
    private View meHistoryLoading;
    private TextView meHistoryEmpty;
    private View meHistoryScroll;
    private LinearLayout meHistoryStrip;

    private ChannelInfo authChannel;
    private boolean authChannelLoaded = false;
    private boolean authChannelLoading = false;
    private List<VideoInfo> historyVideos;
    private boolean historyLoaded = false;
    private boolean historyLoading = false;

    private VideoAdapter subscriptionsAdapter;
    private List<VideoInfo> subscriptionVideos;
    private ListView subscriptionsListView;
    private boolean subscriptionsLoaded = false;
    private boolean subscriptionsLoading = false;

    private View channelsHeader;
    private LinearLayout channelsStrip;
    private List<ChannelInfo> subscribedChannels;
    private boolean channelsLoaded = false;
    private String viewingChannelId = null;
    private List<VideoInfo> channelFeedVideos;
    private boolean channelVideosLoading = false;

    private List<ChannelTile> channelTiles = new ArrayList<ChannelTile>();
    private List<HistoryTile> historyTiles = new ArrayList<HistoryTile>();
    private static final int STRIP_CHECK_INTERVAL = 100;
    private Handler channelsStripHandler = new Handler();
    private Runnable channelsStripCheckRunnable = new Runnable() {
        @Override
        public void run() {
            if (isDestroyedFlag) return;
            checkVisibleStripChannels();
            checkVisibleHistoryItems();
            channelsStripHandler.postDelayed(this, STRIP_CHECK_INTERVAL);
        }
    };

    private static class RetainedState {
        List<VideoInfo> videos;
        boolean isSearchMode;
        boolean homeFeedIsRecommendations;
        String query;
        List<VideoInfo> subscriptionVideos;
        boolean subscriptionsLoaded;
        List<ChannelInfo> subscribedChannels;
        boolean channelsLoaded;
        String viewingChannelId;
        List<VideoInfo> channelFeedVideos;
        ChannelInfo authChannel;
        boolean authChannelLoaded;
        List<VideoInfo> historyVideos;
        boolean historyLoaded;
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        RetainedState state = new RetainedState();
        state.videos = this.videos;
        state.isSearchMode = this.isSearchMode;
        state.homeFeedIsRecommendations = this.isRecommendations;
        if (searchQuery != null) {
            state.query = searchQuery.getText().toString();
        }
        state.subscriptionVideos = this.subscriptionVideos;
        state.subscriptionsLoaded = this.subscriptionsLoaded;
        state.subscribedChannels = this.subscribedChannels;
        state.channelsLoaded = this.channelsLoaded;
        state.viewingChannelId = this.viewingChannelId;
        state.channelFeedVideos = this.channelFeedVideos;
        state.authChannel = this.authChannel;
        state.authChannelLoaded = this.authChannelLoaded;
        state.historyVideos = this.historyVideos;
        state.historyLoaded = this.historyLoaded;
        return state;
    }

    private void setAdapterForView(AbsListView view, VideoAdapter adapter) {
        if (view instanceof ListView) {
            ((ListView) view).setAdapter(adapter);
        } else if (view instanceof GridView) {
            ((GridView) view).setAdapter(adapter);
        }
    }

    private void ensureHomeAdapter() {
        if (adapter == null && listView != null) {
            int layout;
            if (isSearchMode || isRecommendations) {
                layout = R.layout.item_video;
            } else {
                layout = R.layout.item_video_noicon;
            }
            adapter = new VideoAdapter(this, layout, new ArrayList<VideoInfo>());
            setAdapterForView(listView, adapter);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 手表壳：主界面有横向频道条，关掉滑动返回避免误触
        setSwipeBackEnabled(false);
        bindTopBar(R.id.topbar, R.string.app_name, false);
        applyRoundPagePadding();
        // 主页顶栏不再当"返回/退出"用：去掉左边那枚返回箭头，整条点开就是菜单
        stripBackArrow();

        listView = (AbsListView) findViewById(R.id.videos);
        WatchUi.applyListInsets(listView, 0, 0);
        final LinearLayout noPopular = (LinearLayout) findViewById(R.id.no_popular);
        context = this;

        final ImageButton searchBtn;

        // ListView = phones, GridView = tablet
        if (listView instanceof ListView) {
            ListView lv = (ListView) listView;
            View headerView = getLayoutInflater().inflate(R.layout.header_search, lv, false);
            lv.addHeaderView(headerView, null, false);
            lv.setItemsCanFocus(true);
            searchQuery = (AutoCompleteTextView) headerView.findViewById(R.id.search_query);
            searchBtn = (ImageButton) headerView.findViewById(R.id.search_btn);
        } else {
            searchQuery = (AutoCompleteTextView) findViewById(R.id.search_query);
            searchBtn = (ImageButton) findViewById(R.id.search_btn);
        }
        ensureHomeAdapter();

        try {
            metadata = Manager.getInstance().getMetadata();
        } catch(IllegalStateException ignored) {}

        RetainedState retained = (RetainedState) getLastNonConfigurationInstance();
        if (retained != null) {
            videos = retained.videos;
            isSearchMode = retained.isSearchMode;
            isRecommendations = retained.homeFeedIsRecommendations;
            subscriptionVideos = retained.subscriptionVideos;
            subscriptionsLoaded = retained.subscriptionsLoaded;
            subscribedChannels = retained.subscribedChannels;
            channelsLoaded = retained.channelsLoaded;
            viewingChannelId = retained.viewingChannelId;
            channelFeedVideos = retained.channelFeedVideos;
            authChannel = retained.authChannel;
            authChannelLoaded = retained.authChannelLoaded;
            historyVideos = retained.historyVideos;
            historyLoaded = retained.historyLoaded;
        } else if (savedInstanceState != null) {
            isSearchMode = savedInstanceState.getBoolean(STATE_IS_SEARCH_MODE, false);
            isRecommendations = savedInstanceState.getBoolean(STATE_IS_RECOMMENDATIONS, false);
        }

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Object item = parent.getItemAtPosition(position);
                if (item instanceof VideoInfo) {
                    Intent intent = new Intent(MainActivity.this, VideoActivity.class);
                    intent.putExtra("ID", ((VideoInfo) item).id);
                    startActivity(intent);
                }
            }
        });

        autoCompleteAdapter = new AutoCompleteAdapter(this);
        autoCompleteAdapter.setOnSuggestionsLoadedListener(new AutoCompleteAdapter.OnSuggestionsLoadedListener() {
            @Override
            public void onSuggestionsLoaded() {
                if (!isDestroyedFlag && searchQuery != null) {
                    searchQuery.showDropDown();
                }
            }
        });
        searchQuery.setAdapter(autoCompleteAdapter);
        searchQuery.setThreshold(3);

        if (retained != null && retained.query != null) {
            searchQuery.setText(retained.query);
        } else if (savedInstanceState != null) {
            String query = savedInstanceState.getString(STATE_SEARCH_QUERY);
            if (query != null) searchQuery.setText(query);
        }
        searchQuery.dismissDropDown();

        searchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (searchQuery.hasFocus()) {
                    autoCompleteAdapter.setSearchActive(false);
                    autoCompleteAdapter.requestSuggestions(s.toString());
                }
            }
        });
        searchQuery.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                String suggestion = (String) parent.getItemAtPosition(position);
                autoCompleteAdapter.setSearchActive(true);
                searchQuery.setText(suggestion);
                hideKeyboard();
                searchBtn.performClick();
            }
        });
        SearchKeyboard.bindSearchAction(searchQuery, searchBtn);

        searchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String query = searchQuery.getText().toString().trim();
                if (query.length() != 0) {
                    String videoId = extractYouTubeId(query);
                    if (videoId != null) {
                        hideKeyboard();
                        Intent intent = new Intent(MainActivity.this, VideoActivity.class);
                        intent.putExtra("ID", videoId);
                        startActivity(intent);
                        return;
                    }
                    searchQuery.dismissDropDown();
                    autoCompleteAdapter.setSearchActive(true);
                    isSearchMode = true;
                    if (noPopular != null) noPopular.setVisibility(View.GONE);
                    setLoadingVisible(true);
                    View emptyView = findViewById(R.id.empty_videos);
                    if (emptyView != null) emptyView.setVisibility(View.GONE);
                    hideKeyboard();
                    new SearchTask().execute(query);
                }
            }
        });

        if (videos == null) {
            boolean isUpdatingInstances = false;
            if (config.isUpdateInstancesFromUrl()) {
                Calendar now = Calendar.getInstance();
                Calendar lastUpdate = Calendar.getInstance();
                now.setTimeInMillis(System.currentTimeMillis());
                lastUpdate.setTimeInMillis(config.getLastUpdate());
                now.set(Calendar.HOUR_OF_DAY, 0);
                now.set(Calendar.MINUTE, 0);
                now.set(Calendar.SECOND, 0);
                now.set(Calendar.MILLISECOND, 0);
                lastUpdate.set(Calendar.HOUR_OF_DAY, 0);
                lastUpdate.set(Calendar.MINUTE, 0);
                lastUpdate.set(Calendar.SECOND, 0);
                lastUpdate.set(Calendar.MILLISECOND, 0);
                if (Math.round((double) ((now.getTimeInMillis() - lastUpdate.getTimeInMillis()) / (24L * 60 * 60 * 1000))) >= config.getUpdateFrequency()) {
                    isUpdatingInstances = true;
                    new InstancesUpdater(this, this).updateInstances();
                }
            }

            if (!isUpdatingInstances) {
                if (isSearchMode && searchQuery.getText().toString().trim().length() > 0) {
                    setLoadingVisible(true);
                    new SearchTask().execute(searchQuery.getText().toString().trim());
                } else {
                    isSearchMode = false;
                    new PopularTask().execute();
                }
            }
        } else {
            setLoadingVisible(false);
            if (noPopular != null) noPopular.setVisibility(View.GONE);

            int layout;
            if (isSearchMode || isRecommendations) {
                layout = R.layout.item_video;
            } else {
                layout = R.layout.item_video_noicon;
            }

            adapter = new VideoAdapter(this, layout, videos);
            setAdapterForView(listView, adapter);
        }

        // 主功能收进右上角菜单（哔哩终端的手表主页就是这样进功能列表的，不铺常驻 Tab）
        setupPageMenu();
        showTab(0);

        setupSubscriptionsList();

        meStatus = findViewById(R.id.me_status);
        meChannelRow = findViewById(R.id.me_channel_row);
        meChannelIcon = findViewById(R.id.me_channel_icon);
        meChannelTitle = findViewById(R.id.me_channel_title);
        meChannelLoading = findViewById(R.id.me_channel_loading);
        meLoginBtn = findViewById(R.id.btn_me_login);
        meLogoutBtn = findViewById(R.id.btn_me_logout);
        meHistoryTitle = findViewById(R.id.me_history_title);
        meHistoryLoading = findViewById(R.id.me_history_loading);
        meHistoryEmpty = findViewById(R.id.me_history_empty);
        meHistoryScroll = findViewById(R.id.me_history_scroll);
        meHistoryStrip = findViewById(R.id.me_history_strip);

        if (meLoginBtn != null) {
            meLoginBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivityForResult(new Intent(MainActivity.this, LoginActivity.class), REQUEST_LOGIN);
                }
            });
        }

        // 没有 ActionBar 之后，设置入口放到“我的”页
        View meSettingsBtn = findViewById(R.id.btn_me_settings);
        if (meSettingsBtn != null) {
            meSettingsBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                }
            });
        }
        if (meLogoutBtn != null) {
            meLogoutBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        AuthManager.getInstance().clearAccount();
                        toast(R.string.logged_out);
                        authChannel = null;
                        authChannelLoaded = false;
                        authChannelLoading = false;
                        historyVideos = null;
                        historyLoaded = false;
                        historyLoading = false;
                        updateYouTab();
                        subscriptionVideos = null;
                        subscriptionsLoaded = false;
                        updateSubscriptionsUI();
                        videos = null;
                        isSearchMode = false;
                        View loadingView = findViewById(R.id.loading);
                        if (loadingView != null) loadingView.setVisibility(View.VISIBLE);
                        new PopularTask().execute();
                    } catch (IllegalStateException e) {
                        toast(R.string.logout_failed);
                    }
                }
            });
        }
        updateYouTab();
        if (historyLoaded && historyVideos != null) {
            populateHistoryStrip();
        }
    }

    /** 当前所在主页（0 热门 / 1 订阅 / 2 我的）。 */
    private int currentPage = 0;

    /**
     * 右上角菜单：把三个主页、搜索、设置收一枚按钮里，顶栏右侧不再常驻一排 Tab。
     */
    private void setupPageMenu() {
        bindMenu(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPageMenu();
            }
        });
    }

    /** 弹出主页菜单；顶栏整条点击与右上角按钮都走这里。 */
    private void openPageMenu() {
        showMenu(getString(R.string.menu_title),
                new String[] {
                        getString(R.string.tab_home),
                        getString(R.string.tab_subscriptions),
                        getString(R.string.tab_you),
                        getString(R.string.search_hint),
                        getString(R.string.offline_cache),
                        getString(R.string.settings),
                        getString(R.string.menu_crash_log),
                        getString(R.string.menu_player_diag),
                        getString(R.string.menu_share_crash_log),
                        getString(R.string.menu_exit)
                },
                currentPage,
                new WatchMenuView.OnMenuSelectedListener() {
                    @Override
                    public void onMenuSelected(int index) {
                        if (index == 3) {
                            focusSearchField();
                        } else if (index == 4) {
                            startActivity(new Intent(MainActivity.this, OfflineActivity.class));
                        } else if (index == 5) {
                            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                        } else if (index == 6) {
                            withStoragePermission(new Runnable() {
                                @Override
                                public void run() {
                                    showCrashLog();
                                }
                            });
                        } else if (index == 7) {
                            showPlayerDiag();
                        } else if (index == 8) {
                            withStoragePermission(new Runnable() {
                                @Override
                                public void run() {
                                    shareCrashLog();
                                }
                            });
                        } else if (index == 9) {
                            exitApp();
                        } else {
                            showTab(index);
                        }
                    }
                });
    }

    /** 去掉顶栏页码左边那枚返回箭头（它原来是"退出本页"，主页上容易误触）。 */
    private void stripBackArrow() {
        TextView label = (TextView) findViewById(R.id.pageName);
        if (label == null) return;
        label.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
    }

    /**
     * 把 {@code files/last_crash.txt} 摊在屏幕上。
     *
     * <p>手表上取不出 logcat，闪退之后打开这里截图就能看到崩溃点；
     * 文件没有就说明这次运行没崩过。
     */
    /** 存储权限拿到之后要执行的动作（查看/分享日志共用）。 */
    private Runnable pendingStorageAction;
    private static final int REQ_CRASH_STORAGE = 4301;

    /**
     * 公共目录要写权限：没授权就先要一次，无论结果都继续——
     * Android/data 里那份不需要权限，日志本身不会丢。
     */
    private void withStoragePermission(final Runnable action) {
        if (NotPipe.SDK < 23
                || checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            io.github.gohoski.notpipe.NotPipe.syncToPublic();
            action.run();
            return;
        }
        pendingStorageAction = action;
        try {
            requestPermissions(
                    new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_CRASH_STORAGE);
        } catch (Throwable t) {
            pendingStorageAction = null;
            action.run();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_CRASH_STORAGE) return;
        if (grantResults != null && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            io.github.gohoski.notpipe.NotPipe.syncToPublic();
        }
        Runnable action = pendingStorageAction;
        pendingStorageAction = null;
        if (action != null) action.run();
    }

    /**
     * 播放诊断：把 {@code files/player_diag.txt} 摊开。
     *
     * <p>播放页卡在"缓冲中"时，这份记录里有脱敏后的地址、代理、硬解开关、
     * 每次缓冲开始/结束的时刻，以及自愈降到了哪一级——一眼能分出是网络断了还是解码器不行。
     */
    private void showPlayerDiag() {
        String body = io.github.gohoski.notpipe.NotPipe.readDiag("player_diag.txt");
        if (body == null || body.length() == 0) {
            toast(R.string.player_diag_empty);
            return;
        }
        try {
            org.uikit.UikitFullTextActivity.show(this, getString(R.string.menu_player_diag), body, null, 0);
        } catch (Throwable t) {
            toast(R.string.player_diag_empty);
        }
    }

    private void showCrashLog() {
        String text = io.github.gohoski.notpipe.NotPipe.readCrashLog();
        String paths = io.github.gohoski.notpipe.NotPipe.describeCrashTargets();
        String body;
        if (text == null || text.length() == 0) {
            body = getString(R.string.crash_log_empty) + "\n\n" + paths;
        } else {
            body = text + "\n\n" + getString(R.string.crash_log_paths) + "\n" + paths;
        }
        try {
            org.uikit.UikitFullTextActivity.show(this, getString(R.string.menu_crash_log), body, null, 0);
        } catch (Throwable t) {
            toast(body);
        }
    }

    /**
     * 把崩溃日志当纯文本分享出去（微信 / 邮件 / 任意能收文字的应用）。
     *
     * <p>卓易通这类环境没有 ADB、文件管理器也未必能进 Android/data，
     * 分享是唯一不依赖电脑的出口。
     */
    private void shareCrashLog() {
        String text = io.github.gohoski.notpipe.NotPipe.readCrashLog();
        if (text == null || text.length() == 0) {
            toast(R.string.crash_log_empty);
            return;
        }
        try {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.menu_crash_log));
            share.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(share, getString(R.string.menu_share_crash_log)));
        } catch (Throwable t) {
            toast(String.valueOf(t));
        }
    }

    /** 菜单里的"退出"：关掉整个应用的页面栈，再退到后台。 */
    private void exitApp() {
        try {
            if (NotPipe.SDK >= 16) finishAffinity();
            else finish();
        } catch (Throwable t) {
            finish();
        }
        moveTaskToBack(true);
    }

    /** 菜单里的“搜索”：回到首页列表顶部并把焦点丢进搜索框。 */
    private void focusSearchField() {
        showTab(0);
        if (listView != null) listView.setSelection(0);
        if (searchQuery == null) return;
        searchQuery.postDelayed(new Runnable() {
            @Override
            public void run() {
                searchQuery.requestFocus();
                searchQuery.showDropDown();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchQuery, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 120);
    }

    /**
     * 切换三个主页签：热门 / 订阅 / 我的。
     */
    private void showTab(int index) {
        View home = findViewById(R.id.home);
        View subscriptions = findViewById(R.id.subscriptions);
        View me = findViewById(R.id.me);
        if (home != null) home.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        if (subscriptions != null) subscriptions.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        if (me != null) me.setVisibility(index == 2 ? View.VISIBLE : View.GONE);

        currentPage = index;
        setPageTitle(getString(index == 0 ? R.string.tab_home
                : index == 1 ? R.string.tab_subscriptions : R.string.tab_you));

        if (index == 1) {
            loadSubscriptions();
        } else if (index == 2) {
            loadYouTabData();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        channelsStripHandler.removeCallbacks(channelsStripCheckRunnable);
        // detach bitmaps while MainActivity is in the background
        if (listView != null && adapter != null) {
            for (int i = 0; i < listView.getChildCount(); i++) {
                adapter.resetImageView(listView.getChildAt(i));
            }
        }
        if (subscriptionsListView != null && subscriptionsAdapter != null) {
            for (int i = 0; i < subscriptionsListView.getChildCount(); i++) {
                subscriptionsAdapter.resetImageView(subscriptionsListView.getChildAt(i));
            }
        }
        for (int i = 0; i < channelTiles.size(); i++) {
            ChannelTile tile = channelTiles.get(i);
            if (tile != null) {
                tile.iconRequested = false;
                ImageLoader.releaseView(tile.thumb);
            }
        }
        for (int i = 0; i < historyTiles.size(); i++) {
            HistoryTile tile = historyTiles.get(i);
            if (tile != null) {
                tile.thumbRequested = false;
                ImageLoader.releaseView(tile.thumb);
            }
        }
        ImageLoader.releaseView(meChannelIcon);
        if (ImageLoader.isLowRam()) {
            ImageLoader.clearCache();
        }
    }

    private String extractYouTubeId(String query) {
        String url = query.trim();
        int startIndex;
        if (url.startsWith("http://") || url.startsWith("https://")) {
            startIndex = url.indexOf("://") + 3;
        } else {
            startIndex = 0;
            url = "http://" + url;
        }
        String host = url.substring(startIndex);
        int slashIndex = host.indexOf("/");
        String domain = slashIndex >= 0 ? host.substring(0, slashIndex) : host;
        String path = slashIndex >= 0 ? host.substring(slashIndex) : "";
        if (domain.endsWith("youtube.com") && path.startsWith("/watch")) {
            int vIndex = path.indexOf("v=");
            if (vIndex >= 0) {
                int ampIndex = path.indexOf("&", vIndex);
                return ampIndex >= 0 ? path.substring(vIndex + 2, ampIndex) : path.substring(vIndex + 2);
            }
        }
        if (domain.endsWith("youtu.be") && path.length() > 1) {
            int slash = path.indexOf("/", 1);
            return slash >= 0 ? path.substring(1, slash) : path.substring(1);
        }
        return null;
    }

    @Override
    public void onInstancesUpdated() {
        if (isDestroyedFlag) return;
        if (videos == null) {
            if (isSearchMode && searchQuery.getText().toString().trim().length() > 0) {
                findViewById(R.id.no_popular).setVisibility(View.GONE);
                setLoadingVisible(true);
                new SearchTask().execute(searchQuery.getText().toString().trim());
            } else {
                isSearchMode = false;
                new PopularTask().execute();
            }
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.getRepeatCount() == 0) {
            if (isSearchMode) {
                isSearchMode = false;
                searchQuery.setText("");
                findViewById(R.id.no_popular).setVisibility(View.GONE);
                setLoadingVisible(true);
                View emptyView = findViewById(R.id.empty_videos);
                if (emptyView != null) emptyView.setVisibility(View.GONE);
                toast(R.string.confirm_exit);
                new PopularTask().execute();
                return true;
            } else if (viewingChannelId != null) {
                // If viewing a single channel, Back brings you back to the full subscriptions feed
                showFullSubscriptionsFeed();
                return true;
            } else {
                finish();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void hideKeyboard() {
        SearchKeyboard.hideSoftInput(searchQuery);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 基类把顶栏点击设成"退出本页"，主页改成打开菜单；顺手去掉左边那枚返回箭头
        final View bar = findViewById(R.id.top);
        if (bar != null) {
            bar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openPageMenu();
                }
            });
        }
        stripBackArrow();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (subscriptionsAdapter != null) {
            subscriptionsAdapter.notifyDataSetChanged();
        }
        updateYouTab();
        if (historyLoaded && historyVideos != null) {
            if (meHistoryStrip != null && meHistoryStrip.getChildCount() == 0) {
                populateHistoryStrip();
            } else {
                updateHistoryUI();
                checkVisibleHistoryItems();
            }
        }
        updateSubscriptionsUI();
        channelsStripHandler.removeCallbacks(channelsStripCheckRunnable);
        channelsStripHandler.post(channelsStripCheckRunnable);
        autoClearVideoCacheIfDue();
    }

    /**
     * Removes cached videos older than a day at most once per day.
     * Runs only from the main screen, so an active VideoActivity is never affected.
     */
    private void autoClearVideoCacheIfDue() {
        config = ConfigManager.getInstance().getConfig();
        if (!config.isAutoClearCache()) return;

        long now = System.currentTimeMillis();
        long last = config.getLastCacheClear();
        if (last > 0 && last <= now && now - last < CACHE_CLEAR_INTERVAL) return;

        config.setLastCacheClear(now);
        ConfigManager.getInstance().saveConfig(config);

        final Context appContext = getApplicationContext();
        new LegacyTask<Void, Void, Void>() {
            @Override
            protected Void doInBackground(Void... params) {
                try {
                    VideoStorage.clearOlderThan(appContext, CACHE_MAX_AGE);
                } catch (Throwable t) {
                    // 清缓存失败不该影响启动，最多是空间没腾出来
                }
                return null;
            }
        }.execute();
    }

    /**
     * Returns true if a user is currently authorized via AuthManager.
     */
    private boolean isLoggedIn() {
        try {
            return AuthManager.getInstance().isLoggedIn();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private void setupSubscriptionsList() {
        channelsHeader = findViewById(R.id.channels_header);
        channelsStrip =  findViewById(R.id.channels_strip);

        try {
            subscriptionsListView = findViewById(R.id.subscriptions_list);
        } catch (ClassCastException e) {
            subscriptionsListView = null;
        }

        if (subscriptionsListView != null) {
            if (subscribedChannels != null && channelsLoaded) {
                populateChannelStrip();
            }
            if (subscriptionVideos != null && subscriptionsLoaded) {
                bindFeedAdapter();
            }
            subscriptionsListView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    Object item = parent.getItemAtPosition(position);
                    if (item instanceof VideoInfo) {
                        Intent intent = new Intent(MainActivity.this, VideoActivity.class);
                        intent.putExtra("ID", ((VideoInfo) item).id);
                        startActivity(intent);
                    }
                }
            });
        }
        updateSubscriptionsUI();
    }

    /**
     * Returns the list of videos currently displayed in the subscriptions feed:
     * either the latest videos of a selected channel or the full subscriptions feed.
     */
    private List<VideoInfo> getDisplayedFeedVideos() {
        if (viewingChannelId != null) {
            return channelFeedVideos;
        }
        return subscriptionVideos;
    }

    /**
     * Rebuilds the subscriptions feed adapter from the currently displayed video list.
     */
    private void bindFeedAdapter() {
        List<VideoInfo> displayed = getDisplayedFeedVideos();
        if (displayed == null) return;        subscriptionsAdapter = new VideoAdapter(this, R.layout.item_video, displayed);
        if (subscriptionsListView != null) {
            subscriptionsListView.setAdapter(subscriptionsAdapter);
        }
    }

    /**
     * Removes Shorts (videos shorter than the configured threshold) from a feed.
     * Function is made mostly for yt2009 recommendations/subscriptions, which typically do not filter out shorts content.
     * Only applies when enabled; videos whose length is unknown are never removed
     * so real content is not accidentally hidden.
     */
    private List<VideoInfo> filterShorts(List<VideoInfo> feed, boolean enabled) {
        if (!enabled || feed == null) return feed;
        int threshold = config.getShortLengthSeconds();
        if (threshold <= 0) return feed;
        List<VideoInfo> filtered = new ArrayList<VideoInfo>();
        for (int i = 0; i < feed.size(); i++) {
            VideoInfo video = feed.get(i);
            int lengthSeconds = parseDurationSeconds(video.duration);
            if (lengthSeconds >= 0 && lengthSeconds < threshold) continue;
            filtered.add(video);
        }
        return filtered;
    }

    /**
     * Parses a duration string into a total number of seconds.
     * Accepts the formats produced by {@link io.github.gohoski.notpipe.Utils#formatDuration(int)}
     * ("M:SS" or "H:MM:SS"), as well as plain integer seconds.
     *
     * @param duration The duration string from a VideoInfo. May be null or empty
     *                 when the API did not provide a length.
     * @return The duration in seconds, or -1 if it could not be parsed.
     */
    private static int parseDurationSeconds(String duration) {
        if (duration == null) return -1;
        duration = duration.trim();
        if (duration.length() == 0) return -1;
        // convert 0:00 type string to int seconds
        // length int value to VideoInfo class is not added because not all APIs return
        // length int value; additionally we need seconds as a number only for this use-case
        String[] parts = duration.split(":");
        if (parts.length == 0) return -1;
        int total = 0;
        try {
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i].trim();
                if (part.length() == 0) return -1;
                int value = Integer.parseInt(part);
                int factor = 1;
                for (int j = i + 1; j < parts.length; j++) {
                    factor *= 60;
                }
                total += value * factor;
            }
            return total;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void populateChannelStrip() {
        if (channelsStrip == null || isDestroyedFlag) return;
        channelsStrip.removeAllViews();
        channelTiles.clear();
        if (subscribedChannels == null || subscribedChannels.isEmpty()) {
            channelsHeader.setVisibility(View.GONE);
            return;
        }
        channelsHeader.setVisibility(View.VISIBLE);
        LayoutInflater inflater = getLayoutInflater();
        for (int i = 0; i < subscribedChannels.size(); i++) {
            final ChannelInfo channel = subscribedChannels.get(i);
            View row = inflater.inflate(R.layout.item_channel_strip, channelsStrip, false);
            TextView title = (TextView) row.findViewById(R.id.channel_title);
            ImageView thumb = (ImageView) row.findViewById(R.id.channel_thumb);
            title.setText(channel.title);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onChannelTileClicked(channel.id);
                }
            });
            channelsStrip.addView(row);
            channelTiles.add(new ChannelTile(channel, thumb, row));
        }
        updateChannelStripSelection();
        checkVisibleStripChannels();
    }

    private void onChannelTileClicked(String channelId) {
        if (channelVideosLoading) return;
        if (channelId.equals(viewingChannelId)) {
            // tapping again deselects and returns to full subscriptions feed
            showFullSubscriptionsFeed();
        } else {
            // Select channel
            openSubscribedChannel(channelId);
        }
    }

    private void updateChannelStripSelection() {
        for (int i = 0; i < channelTiles.size(); i++) {
            ChannelTile tile = channelTiles.get(i);
            boolean isSelected = viewingChannelId != null && viewingChannelId.equals(tile.channel.id);
            if (tile.thumb != null) {
                tile.thumb.setSelected(isSelected);
            }
            if (tile.rootView != null) {
                tile.rootView.setSelected(isSelected);
            }
        }
    }

    private void checkVisibleStripChannels() {
        if (channelsStrip == null || channelsStrip.getChildCount() == 0) return;
        if (channelsHeader == null || channelsHeader.getVisibility() != View.VISIBLE) return;
        if (subscriptionsListView != null && subscriptionsListView.getVisibility() != View.VISIBLE) return;
        if (!channelsStrip.isShown()) return;

        Rect visibleBounds = new Rect();
        boolean stripVisible = channelsStrip.getLocalVisibleRect(visibleBounds);

        for (int i = 0; i < channelsStrip.getChildCount(); i++) {
            View child = channelsStrip.getChildAt(i);
            if (child == null || child.getWidth() == 0 || child.getHeight() == 0) continue;

            if (channelTiles.size() > i) {
                ChannelTile tile = channelTiles.get(i);
                if (tile == null) continue;

                boolean isVisible = stripVisible && visibleBounds.intersects(
                        child.getLeft(), child.getTop(), child.getRight(), child.getBottom());

                if (isVisible) {
                    if (!tile.iconRequested) {
                        tile.iconRequested = true;
                        ImageLoader.loadImage(tile.channel.thumbnail, tile.thumb);
                    }
                } else {
                    if (tile.iconRequested) {
                        tile.iconRequested = false;
                        if (tile.thumb != null) {
                            tile.thumb.setImageDrawable(null);
                        }
                    }
                }
            }
        }
    }

    private static class ChannelTile {
        ChannelInfo channel;
        ImageView thumb;
        View rootView;
        boolean iconRequested = false;

        ChannelTile(ChannelInfo channel, ImageView thumb, View rootView) {
            this.channel = channel;
            this.thumb = thumb;
            this.rootView = rootView;
        }
    }

    private void openSubscribedChannel(String channelId) {
        if (channelId == null || channelId.length() == 0 || channelVideosLoading) return;
        viewingChannelId = channelId;
        channelFeedVideos = null;
        channelVideosLoading = true;
        updateChannelStripSelection();
        View subLoading = findViewById(R.id.subscriptions_loading);
        if (subLoading != null) subLoading.setVisibility(View.VISIBLE);
        View subEmpty = findViewById(R.id.subscriptions_empty);
        if (subEmpty != null) subEmpty.setVisibility(View.GONE);
        updateSubscriptionsUI();
        ChannelInfo info = findSubscribedChannel(channelId);
        if (info != null && info.thumbnail != null && info.thumbnail.length() > 0) {
            ChannelIconResolver.setResolved(channelId, info.thumbnail);
        }
        new ChannelVideosTask().execute(channelId, info);
    }

    /**
     * Finds a subscribed channel's cached info by its ID, or null if not found.
     */
    private ChannelInfo findSubscribedChannel(String channelId) {
        if (subscribedChannels == null) return null;
        for (int i = 0; i < subscribedChannels.size(); i++) {
            ChannelInfo channel = subscribedChannels.get(i);
            if (channel != null && channel.id != null && channel.id.equals(channelId)) {
                return channel;
            }
        }
        return null;
    }

    /**
     * Returns from a channel video list back to the full subscriptions feed.
     */
    private void showFullSubscriptionsFeed() {
        viewingChannelId = null;
        channelFeedVideos = null;
        updateChannelStripSelection();
        bindFeedAdapter();
        updateSubscriptionsUI();
    }

    /**
     * Refreshes subscriptions tab visibility from login state and cached data.
     */
    private void updateSubscriptionsUI() {
        boolean loggedIn = isLoggedIn();
        View subHint = findViewById(R.id.subscriptions_hint);
        View subLoading = findViewById(R.id.subscriptions_loading);
        View subEmpty = findViewById(R.id.subscriptions_empty);
        if (subHint != null)
            subHint.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        if (!loggedIn) {
            if (channelsHeader != null) channelsHeader.setVisibility(View.GONE);
            if (subLoading != null) subLoading.setVisibility(View.GONE);
            if (subEmpty != null) subEmpty.setVisibility(View.GONE);
            if (subscriptionsListView != null) subscriptionsListView.setVisibility(View.GONE);
            return;
        }
        boolean hasChannels = channelsLoaded && subscribedChannels != null && !subscribedChannels.isEmpty();
        if (channelsHeader != null)
            channelsHeader.setVisibility(hasChannels ? View.VISIBLE : View.GONE);
        boolean isLoading = subscriptionsLoading || channelVideosLoading;
        if (subLoading != null)
            subLoading.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        List<VideoInfo> displayed = getDisplayedFeedVideos();
        boolean hasVideos = displayed != null && !displayed.isEmpty();
        if (subscriptionsListView != null)
            subscriptionsListView.setVisibility(hasVideos && !channelVideosLoading ? View.VISIBLE : View.GONE);
        boolean showEmpty = subscriptionsLoaded && !isLoading && !hasVideos && viewingChannelId == null;
        if (subEmpty != null)
            subEmpty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
    }

    /**
     * Loads the subscriptions feed on demand, i.e. only when the user opens
     * the Subscriptions tab. Shows cached data when already loaded and ignores
     * calls while a load is in progress, so startup never triggers a request.
     */
    private void loadSubscriptions() {
        if (!isLoggedIn()) {
            updateSubscriptionsUI();
            return;
        }
        if (subscriptionsLoaded && subscriptionVideos != null) {
            updateSubscriptionsUI();
            return;
        }
        if (subscriptionsLoading) {
            return;
        }
        if (subscriptionsListView == null) {
            try {
                subscriptionsListView = (ListView) findViewById(R.id.subscriptions_list);
            } catch (ClassCastException e) {
                subscriptionsListView = null;
            }
            if (subscriptionsListView == null) return;
        }
        subscriptionsLoading = true;
        View subLoading = findViewById(R.id.subscriptions_loading);
        if (subLoading != null) subLoading.setVisibility(View.VISIBLE);
        View subEmpty = findViewById(R.id.subscriptions_empty);
        if (subEmpty != null) subEmpty.setVisibility(View.GONE);
        new SubscriptionsTask().execute();
    }

    private void updateYouTab() {
        boolean loggedIn = isLoggedIn();
        if (meStatus != null) {
            meStatus.setText(loggedIn ? R.string.logged_in : R.string.not_logged_in);
            meStatus.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        }
        if (meLoginBtn != null) meLoginBtn.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        if (meChannelRow != null) meChannelRow.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        if (loggedIn) {
            // While the account is loading show a ProgressBar instead of plain
            // "Loading" text, keeping the row (and the Logout button on the
            // right) visible so the user can log out even if it never loads.
            // Once loaded, the ProgressBar below takes over for history videos.
            boolean channelLoading = authChannelLoading;
            if (meChannelLoading != null) {
                meChannelLoading.setVisibility(channelLoading ? View.VISIBLE : View.GONE);
            }
            if (meChannelTitle != null) {
                meChannelTitle.setVisibility(channelLoading ? View.GONE : View.VISIBLE);
                if (!channelLoading) {
                    if (authChannel != null && authChannel.title != null && authChannel.title.length() > 0) {
                        meChannelTitle.setText(authChannel.title);
                    } else {
                        meChannelTitle.setText("");
                    }
                }
            }
            if (meChannelIcon != null) {
                if (channelLoading) {
                    meChannelIcon.setVisibility(View.GONE);
                    meChannelIcon.setImageDrawable(null);
                } else if (authChannel != null && authChannel.thumbnail != null && authChannel.thumbnail.length() > 0) {
                    meChannelIcon.setVisibility(View.VISIBLE);
                    ImageLoader.loadImage(authChannel.thumbnail, meChannelIcon);
                } else {
                    meChannelIcon.setVisibility(View.GONE);
                    meChannelIcon.setImageDrawable(null);
                }
            }
        } else {
            if (meChannelIcon != null) meChannelIcon.setImageDrawable(null);
            if (meChannelTitle != null) meChannelTitle.setText("");
            if (meChannelLoading != null) meChannelLoading.setVisibility(View.GONE);
            if (meHistoryTitle != null) meHistoryTitle.setVisibility(View.GONE);
            if (meHistoryLoading != null) meHistoryLoading.setVisibility(View.GONE);
            if (meHistoryEmpty != null) meHistoryEmpty.setVisibility(View.GONE);
            if (meHistoryScroll != null) meHistoryScroll.setVisibility(View.GONE);
        }
        updateHistoryUI();

        updateSubscriptionsUI();
        if (!loggedIn) {
            authChannel = null;
            authChannelLoaded = false;
            authChannelLoading = false;
            historyVideos = null;
            historyLoaded = false;
            historyLoading = false;
            historyTiles.clear();
            if (meHistoryStrip != null) meHistoryStrip.removeAllViews();
            subscriptionVideos = null;
            subscriptionsLoaded = false;
            subscriptionsLoading = false;
            subscribedChannels = null;
            channelsLoaded = false;
            viewingChannelId = null;
            channelFeedVideos = null;
            channelVideosLoading = false;
            updateHistoryUI();
            updateSubscriptionsUI();
        }
    }

    /**
     * Loads the auth channel and watch history on demand, i.e. only when logged in.
     * Cached data is shown immediately, concurrent loads are ignored.
     * Channel loads first; history starts only after the channel has loaded
     * so just one spinner shows at a time (channel row, then history).
     */
    private void loadYouTabData() {
        if (!isLoggedIn()) {
            updateYouTab();
            return;
        }
        updateYouTab();
        boolean needChannel = !authChannelLoaded && !authChannelLoading;
        boolean needHistory = !historyLoaded && !historyLoading;
        if (!needChannel && !needHistory) {
            updateHistoryUI();
            return;
        }
        Account account;
        Auth auth;
        try {
            account = AuthManager.getInstance().getAccount();
            auth = AuthManager.getInstance().getAuth();
        } catch (IllegalStateException e) {
            return;
        }
        if (account == null || auth == null) return;
        if (needChannel) {
            authChannelLoading = true;
            updateYouTab();
            updateHistoryUI();
            new AuthChannelTask().execute();
            // History is chained from AuthChannelTask.onPostExecute.
        } else if (needHistory) {
            startHistoryLoad();
        }
    }

    /**
     * Starts the history load. Called either directly when the channel is
     * already cached, or chained after the channel finishes loading.
     */
    private void startHistoryLoad() {
        if (historyLoaded || historyLoading) return;
        if (!isLoggedIn()) return;
        try {
            if (AuthManager.getInstance().getAccount() == null
                    || AuthManager.getInstance().getAuth() == null) {
                return;
            }
        } catch (IllegalStateException e) {
            return;
        }
        historyLoading = true;
        updateHistoryUI();
        new HistoryTask().execute();
    }

    /**
     * Refreshes history section visibility from login state and cached data.
     * Hidden entirely while the account itself is still loading so only the
     * channel-row spinner shows first; the history spinner follows afterwards.
     */
    private void updateHistoryUI() {
        if (meHistoryTitle == null) return;
        if (!isLoggedIn()) return;
        if (authChannelLoading && !authChannelLoaded) {
            if (meHistoryLoading != null) meHistoryLoading.setVisibility(View.GONE);
            meHistoryTitle.setVisibility(View.GONE);
            if (meHistoryEmpty != null) meHistoryEmpty.setVisibility(View.GONE);
            if (meHistoryScroll != null) meHistoryScroll.setVisibility(View.GONE);
            return;
        }
        boolean loading = historyLoading && (historyVideos == null || historyVideos.isEmpty());
        if (meHistoryLoading != null) meHistoryLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (!historyLoaded && !historyLoading) {
            meHistoryTitle.setVisibility(View.GONE);
            if (meHistoryEmpty != null) meHistoryEmpty.setVisibility(View.GONE);
            if (meHistoryScroll != null) meHistoryScroll.setVisibility(View.GONE);
            return;
        }
        boolean hasVideos = historyVideos != null && !historyVideos.isEmpty();
        meHistoryTitle.setVisibility(View.VISIBLE);
        if (meHistoryScroll != null) meHistoryScroll.setVisibility(hasVideos ? View.VISIBLE : View.GONE);
        if (meHistoryEmpty != null) meHistoryEmpty.setVisibility(!loading && !hasVideos ? View.VISIBLE : View.GONE);
    }

    /**
     * Rebuilds the history strip from cached history videos.
     * Uses the dedicated small item_history layout (160dip fixed width,
     * thumbnail is 16:9 so ~90dip tall). Thumbnails are NOT loaded here;
     * checkVisibleHistoryItems() loads only the on-screen ones, same as
     * the channel strip.
     */
    private void populateHistoryStrip() {
        if (meHistoryStrip == null || isDestroyedFlag) return;
        meHistoryStrip.removeAllViews();
        historyTiles.clear();
        if (historyVideos == null || historyVideos.isEmpty()) {
            updateHistoryUI();
            return;
        }
        LayoutInflater inflater = getLayoutInflater();
        int limit = Math.min(historyVideos.size(), MAX_HISTORY_STRIP_ITEMS);
        for (int i = 0; i < limit; i++) {
            final VideoInfo video = historyVideos.get(i);
            if (video == null) continue;
            View row = inflater.inflate(R.layout.item_history, meHistoryStrip, false);
            TextView title = (TextView) row.findViewById(R.id.video_title);
            TextView channel = (TextView) row.findViewById(R.id.channel_title);
            ImageView thumb = (ImageView) row.findViewById(R.id.video_thumbnail);
            TextView duration = (TextView) row.findViewById(R.id.duration);
            if (title != null) title.setText(video.title);
            if (channel != null) {
                String views = video.views > 0 ? getString(R.string.views, Utils.formatNumber(MainActivity.this, video.views)) : null;
                if (video.channel != null && video.channel.length() > 0) {
                    if (views != null) {
                        channel.setText(video.channel + " · " + views);
                    } else {
                        channel.setText(video.channel);
                    }
                    channel.setVisibility(View.VISIBLE);
                } else if (views != null) {
                    channel.setText(views);
                    channel.setVisibility(View.VISIBLE);
                } else {
                    channel.setVisibility(View.GONE);
                }
            }
            if (duration != null) {
                if (video.duration != null && video.duration.length() > 0) {
                    duration.setText(video.duration);
                    duration.setVisibility(View.VISIBLE);
                } else {
                    duration.setVisibility(View.GONE);
                }
            }
            if (thumb != null) {
                thumb.setImageDrawable(null);
            }
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(MainActivity.this, VideoActivity.class);
                    intent.putExtra("ID", video.id);
                    startActivity(intent);
                }
            });
            meHistoryStrip.addView(row);
            historyTiles.add(new HistoryTile(video, thumb));
        }
        updateHistoryUI();
        checkVisibleHistoryItems();
    }

    private static class HistoryTile {
        VideoInfo video;
        ImageView thumb;
        boolean thumbRequested = false;

        HistoryTile(VideoInfo video, ImageView thumb) {
            this.video = video;
            this.thumb = thumb;
        }
    }

    /**
     * Loads thumbnails only for history cards currently visible on screen,
     * unloading off-screen ones to free RAM. Mirrors checkVisibleStripChannels().
     * Polled every STRIP_CHECK_INTERVAL from channelsStripCheckRunnable.
     */
    private void checkVisibleHistoryItems() {
        if (meHistoryStrip == null || meHistoryStrip.getChildCount() == 0) return;
        if (meHistoryScroll == null || meHistoryScroll.getVisibility() != View.VISIBLE) return;
        if (!meHistoryStrip.isShown()) return;

        Rect visibleBounds = new Rect();
        boolean stripVisible = meHistoryStrip.getLocalVisibleRect(visibleBounds);

        for (int i = 0; i < meHistoryStrip.getChildCount(); i++) {
            View child = meHistoryStrip.getChildAt(i);
            if (child == null || child.getWidth() == 0 || child.getHeight() == 0) continue;

            if (historyTiles.size() > i) {
                HistoryTile tile = historyTiles.get(i);
                if (tile == null) continue;

                boolean isVisible = stripVisible && visibleBounds.intersects(
                        child.getLeft(), child.getTop(), child.getRight(), child.getBottom());

                if (isVisible) {
                    if (!tile.thumbRequested) {
                        tile.thumbRequested = true;
                        ImageLoader.loadImage(tile.video.thumbnail, tile.thumb);
                    }
                } else {
                    if (tile.thumbRequested) {
                        tile.thumbRequested = false;
                        if (tile.thumb != null) {
                            tile.thumb.setImageDrawable(null);
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (searchQuery != null) {
            outState.putString(STATE_SEARCH_QUERY, searchQuery.getText().toString());
        }
        outState.putBoolean(STATE_IS_SEARCH_MODE, isSearchMode);
        outState.putBoolean(STATE_IS_RECOMMENDATIONS, isRecommendations);
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        if (adapter != null) {
            try {
                super.onRestoreInstanceState(savedInstanceState);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        ImageLoader.clearCache();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isDestroyedFlag = true;
        channelsStripHandler.removeCallbacks(channelsStripCheckRunnable);
        if (isFinishing()) {
            ImageLoader.clearCache();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_LOGIN && resultCode == RESULT_OK) {
            authChannel = null;
            authChannelLoaded = false;
            authChannelLoading = false;
            historyVideos = null;
            historyLoaded = false;
            historyLoading = false;
            historyTiles.clear();
            if (meHistoryStrip != null) meHistoryStrip.removeAllViews();
            updateYouTab();
            // Refresh feed to show recommendations after successful login
            videos = null;
            isSearchMode = false;
            subscriptionVideos = null;
            subscriptionsLoaded = false;
            subscriptionsLoading = false;
            updateSubscriptionsUI();
            View loadingView = findViewById(R.id.loading);
            if (loadingView != null) loadingView.setVisibility(View.VISIBLE);
            View noPopularView = findViewById(R.id.no_popular);
            if (noPopularView != null) noPopularView.setVisibility(View.GONE);
            // Switch to Home tab to show new feed
            showTab(0);
            new PopularTask().execute();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            finish();
            return true;
        } else if (item.getItemId() == R.id.menu_about) {
            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setPadding(15, 15, 15, 15);

            final TextView app = new TextView(this);
            app.setText(getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME);
            app.setTypeface(null, Typeface.BOLD);
            app.setTextSize(20);
            app.setGravity(Gravity.CENTER_HORIZONTAL);
            layout.addView(app);

            final ImageView imageView = new ImageView(this);
            imageView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            imageView.setImageResource(R.drawable.main_icon);
            layout.addView(imageView);

            final TextView text = new TextView(this);
            text.setText(getString(R.string.about_) + "\n\nMIT License\n" +
                    "\n" +
                    "Copyright (c) 2021-2025 Arman Jussupgaliyev\n" +
                    "\n" +
                    "Permission is hereby granted, free of charge, to any person obtaining a copy\n" +
                    "of this software and associated documentation files (the \"Software\"), to deal\n" +
                    "in the Software without restriction, including without limitation the rights\n" +
                    "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell\n" +
                    "copies of the Software, and to permit persons to whom the Software is\n" +
                    "furnished to do so, subject to the following conditions:\n" +
                    "\n" +
                    "The above copyright notice and this permission notice shall be included in all\n" +
                    "copies or substantial portions of the Software.\n" +
                    "\n" +
                    "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR\n" +
                    "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,\n" +
                    "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE\n" +
                    "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER\n" +
                    "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,\n" +
                    "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE\n" +
                    "SOFTWARE.");
            layout.addView(text);

            ScrollView scrollView = new ScrollView(this);
            scrollView.addView(layout);

            new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.app_name)
                    .setView(scrollView)
                    .setNeutralButton(android.R.string.ok, null).show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private class SearchTask extends LegacyTask<String, Void, SearchResult> {
        @Override
        protected void onBackgroundError(Throwable error) {
            // 搜索失败要能看见原因，不能只是列表没动
            io.github.gohoski.notpipe.NotPipe.appendDiag("SearchTask", error);
            View loadingView = findViewById(R.id.loading);
            if (loadingView != null) loadingView.setVisibility(View.GONE);
            toast(getString(R.string.search_failed, String.valueOf(error)));
        }

        @Override
        protected SearchResult doInBackground(String... params) {
            SearchResult result = new SearchResult();
            try {
                if (metadata != null) {
                    result.videos = metadata.search(params[0]);
                } else {
                    result.error = new Exception("Metadata client not initialized.");
                }
            } catch (Exception e) {
                result.error = e;
            }
            return result;
        }

        @Override
        protected void onPostExecute(SearchResult result) {
            if (isDestroyedFlag) return;
            ImageLoader.cancelAllLoads();
            View loadingView = findViewById(R.id.loading);
            if (loadingView != null) loadingView.setVisibility(View.GONE);
            TextView emptyView = (TextView) findViewById(R.id.empty_videos);
            if (result.error != null) {
                toast(getString(R.string.search_failed, result.error.getMessage()));
                if (emptyView != null) emptyView.setVisibility(View.GONE);
            } else if (result.videos != null) {
                videos = result.videos;
                adapter = new VideoAdapter(MainActivity.this, R.layout.item_video, videos);
                if (listView != null) {
                    setAdapterForView(listView, adapter);
                }
                if (emptyView != null) {
                    if (videos == null || videos.isEmpty()) {
                        emptyView.setVisibility(View.VISIBLE);
                    } else {
                        emptyView.setVisibility(View.GONE);
                    }
                }
            }
        }
    }

    private class SearchResult {
        List<VideoInfo> videos;
        Exception error;
    }

    private class PopularTask extends LegacyTask<Void, Void, PopularResult> {
        @Override
        protected PopularResult doInBackground(Void... params) {
            PopularResult result = new PopularResult();
            try {
                try {
                    if (AuthManager.getInstance().isLoggedIn()) {
                        Account account = AuthManager.getInstance().getAccount();
                        Auth auth = AuthManager.getInstance().getAuth();
                        if (account != null && auth != null) {
                            try {
                                List<VideoInfo> rec = auth.getRecommendations(account);
                                if (rec != null && !rec.isEmpty()) {
                                    result.videos = rec;
                                    result.isRecommendations = true;
                                    return result;
                                }
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }
                    }
                } catch (IllegalStateException ignored) {}

                Metadata popularApi = null;
                try {
                    popularApi = Manager.getInstance().getPopularMetadata();
                } catch (Exception ignored) {}
                if (popularApi != null) {
                    try {
                        result.videos = popularApi.getPopularVideos();
                        return result;
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
                if (metadata != null) {
                    result.videos = metadata.getPopularVideos();
                } else {
                    result.error = new Exception("Popular unavailable");
                }
            } catch (Exception e) {
                e.printStackTrace();
                result.error = e;
            }
            return result;
        }

        @Override
        protected void onPostExecute(PopularResult result) {
            if (isDestroyedFlag) return;
            View loadingView = findViewById(R.id.loading);
            if (loadingView != null) loadingView.setVisibility(View.GONE);
            View noPopularView = findViewById(R.id.no_popular);
            TextView emptyView = (TextView) findViewById(R.id.empty_videos);
            if (emptyView != null) emptyView.setVisibility(View.GONE);
            if (result.error != null) {
                if (noPopularView != null) noPopularView.setVisibility(View.VISIBLE);
                result.error.printStackTrace();
            } else {
                result.videos = filterShorts(result.videos, config.isHideShortsRecommendations());
                if (metadata == null || result.videos == null || result.videos.size() == 0) {
                    if (noPopularView != null) noPopularView.setVisibility(View.VISIBLE);
                } else {
                    if (noPopularView != null) noPopularView.setVisibility(View.GONE);
                    videos = result.videos;
                    isRecommendations = result.isRecommendations;
                    int layout = result.isRecommendations ? R.layout.item_video : R.layout.item_video_noicon;
                    adapter = new VideoAdapter(context, layout, videos);
                    if (listView != null) {
                        setAdapterForView(listView, adapter);
                    }
                }
            }
        }
    }

    private class PopularResult {
        List<VideoInfo> videos;
        boolean isRecommendations;
        Exception error;
    }

    private class SubscriptionsTask extends LegacyTask<Void, Void, SubscriptionsResult> {
        @Override
        protected SubscriptionsResult doInBackground(Void... params) {
            SubscriptionsResult result = new SubscriptionsResult();
            try {
                Account account = AuthManager.getInstance().getAccount();
                Auth auth = AuthManager.getInstance().getAuth();
                if (account == null || auth == null) {
                    result.error = new Exception("Not logged in");
                } else {
                    try {
                        result.channels = auth.getSubscribedChannels(account);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    // Show the channel list immediately while the video feed
                    // is still loading for gradual loading without sudden hides.
                    if (result.channels != null) {
                        final List<ChannelInfo> earlyChannels = result.channels;
                        MainActivity.this.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isDestroyedFlag || !isLoggedIn()) return;
                                subscribedChannels = earlyChannels;
                                channelsLoaded = true;
                                populateChannelStrip();
                                updateSubscriptionsUI();
                            }
                        });
                    }
                    result.videos = auth.getSubscriptionsFeed(account);
                }
            } catch (Exception e) {
                e.printStackTrace();
                result.error = e;
            }
            return result;
        }

        @Override
        protected void onPostExecute(SubscriptionsResult result) {
            subscriptionsLoading = false;
            if (isDestroyedFlag) return;
            View loadingView = findViewById(R.id.subscriptions_loading);
            if (loadingView != null) loadingView.setVisibility(View.GONE);
            if (result.channels != null) {
                subscribedChannels = result.channels;
                channelsLoaded = true;
                populateChannelStrip();
            }
            if (!isLoggedIn()) {
                updateSubscriptionsUI();
                return;
            }
            if (result.error != null) {
                toast(getString(R.string.subscriptions_failed, result.error.getMessage()));
                updateSubscriptionsUI();
            } else if (result.videos != null) {
                subscriptionVideos = filterShorts(result.videos, config.isHideShortsSubscriptions());
                subscriptionsLoaded = true;
                bindFeedAdapter();
                updateSubscriptionsUI();
            } else {
                updateSubscriptionsUI();
            }
        }
    }

    private class SubscriptionsResult {
        List<VideoInfo> videos;
        List<ChannelInfo> channels;
        Exception error;
    }

    private class ChannelVideosTask extends LegacyTask<Object, Void, ChannelVideosResult> {
        @Override
        protected ChannelVideosResult doInBackground(Object... params) {
            ChannelVideosResult result = new ChannelVideosResult();
            result.channelId = (String) params[0];
            // Channel video endpoints don't return channel metadata, so reuse
            // the info (name and icon) already loaded for the strip tile.
            ChannelInfo info = params.length > 1 ? (ChannelInfo) params[1] : null;
            try {
                ChannelApi channelApi = Manager.getInstance().getChannelApi();
                result.videos = channelApi.getChannelVideos(result.channelId, 0);
            } catch (Exception e) {
                e.printStackTrace();
                result.error = e;
            }
            if (result.videos != null && info != null) {
                applyChannelMetadata(result.videos, info);
            }
            return result;
        }

        @Override
        protected void onPostExecute(ChannelVideosResult result) {
            channelVideosLoading = false;
            if (isDestroyedFlag) return;
            if (result.channelId == null || !result.channelId.equals(viewingChannelId)) return;
            View subLoading = findViewById(R.id.subscriptions_loading);
            if (subLoading != null) subLoading.setVisibility(View.GONE);
            if (result.error != null) {
                toast(getString(R.string.channel_videos_failed, result.error.getMessage()));
                viewingChannelId = null;
                channelFeedVideos = null;
                updateChannelStripSelection();
                updateSubscriptionsUI();
                return;
            }
            channelFeedVideos = result.videos != null ? result.videos : new ArrayList<VideoInfo>();
            bindFeedAdapter();
            updateSubscriptionsUI();
        }
    }

    /**
     * Fills in channel name, icon URL and channel ID on videos returned by
     * channel endpoints (which don't include this metadata), reusing the info
     * already fetched with the subscribed channels list. The icon URL matches
     * the strip tile's, so ImageLoader serves it straight from the memory cache
     * instead of downloading it again for every video row.
     */
    private static void applyChannelMetadata(List<VideoInfo> videos, ChannelInfo info) {
        boolean hasTitle = info.title != null && info.title.length() > 0;
        boolean hasIcon = info.thumbnail != null && info.thumbnail.length() > 0;
        if (!hasTitle && !hasIcon) return;
        for (int i = 0; i < videos.size(); i++) {
            VideoInfo video = videos.get(i);
            boolean needsTitle = hasTitle && (video.channel == null || video.channel.length() == 0);
            boolean needsIcon = hasIcon && (video.channelThumbnail == null || video.channelThumbnail.length() == 0);
            if (!needsTitle && !needsIcon && video.channelId != null) continue;
            videos.set(i, new VideoInfo(
                    video.id, video.title, video.thumbnail,
                    needsTitle ? info.title : video.channel,
                    needsIcon ? info.thumbnail : video.channelThumbnail,
                    video.channelId != null ? video.channelId : info.id,
                    video.duration, video.views, video.publishedAt));
        }
    }

    private class ChannelVideosResult {
        String channelId;
        List<VideoInfo> videos;
        Exception error;
    }

    private class AuthChannelTask extends LegacyTask<Void, Void, AuthChannelResult> {
        @Override
        protected AuthChannelResult doInBackground(Void... params) {
            AuthChannelResult result = new AuthChannelResult();
            try {
                Account account = AuthManager.getInstance().getAccount();
                Auth auth = AuthManager.getInstance().getAuth();
                if (account == null || auth == null) {
                    result.error = new Exception("Not logged in");
                } else {
                    result.channel = auth.getAuthChannel(account);
                }
            } catch (Exception e) {
                e.printStackTrace();
                result.error = e;
            }
            return result;
        }

        @Override
        protected void onPostExecute(AuthChannelResult result) {
            authChannelLoading = false;
            if (isDestroyedFlag) return;
            if (!isLoggedIn()) return;
            if (result.error != null) {
                authChannelLoaded = true;
                updateYouTab();
            } else {
                authChannel = result.channel;
                authChannelLoaded = true;
                updateYouTab();
            }
            // Chain history after the channel so spinners appear sequentially.
            startHistoryLoad();
        }
    }

    private class AuthChannelResult {
        ChannelInfo channel;
        Exception error;
    }

    private class HistoryTask extends LegacyTask<Void, Void, HistoryResult> {
        @Override
        protected HistoryResult doInBackground(Void... params) {
            HistoryResult result = new HistoryResult();
            try {
                Account account = AuthManager.getInstance().getAccount();
                Auth auth = AuthManager.getInstance().getAuth();
                if (account == null || auth == null) {
                    result.error = new Exception("Not logged in");
                } else {
                    result.videos = auth.getHistory(account);
                }
            } catch (Exception e) {
                e.printStackTrace();
                result.error = e;
            }
            return result;
        }

        @Override
        protected void onPostExecute(HistoryResult result) {
            historyLoading = false;
            if (isDestroyedFlag) return;
            if (!isLoggedIn()) return;
            if (result.error != null) {
                historyLoaded = true;
                historyVideos = new ArrayList<VideoInfo>();
                updateHistoryUI();
            } else {
                historyVideos = result.videos != null ? result.videos : new ArrayList<VideoInfo>();
                historyLoaded = true;
                populateHistoryStrip();
            }
        }
    }

    private class HistoryResult {
        List<VideoInfo> videos;
        Exception error;
    }
}
