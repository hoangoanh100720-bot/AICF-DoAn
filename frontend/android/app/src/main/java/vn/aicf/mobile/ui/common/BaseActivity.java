package vn.aicf.mobile.ui.common;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.tabs.TabLayout;

import java.util.function.IntConsumer;

import retrofit2.Call;
import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.model.Account;

// Khung chung của mọi màn hình: thanh tiêu đề có nút quay lại, kéo xuống để tải lại, gọi API, tự tải lại định kỳ.
public abstract class BaseActivity extends AppCompatActivity {

    protected TabLayout tabs;
    protected LinearLayout header;
    protected LinearLayout content;
    protected LinearLayout bottom;
    protected RecyclerView list;
    protected TextView empty;
    protected SwipeRefreshLayout refresh;
    protected ExtendedFloatingActionButton fab;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int repeatMs;
    private final Runnable repeater = new Runnable() {
        @Override
        public void run() {
            load();
            handler.postDelayed(this, repeatMs);
        }
    };

    protected void load() {
    }

    protected void useList(String title) {
        setContentView(R.layout.activity_list);
        tabs = findViewById(R.id.tabs);
        header = findViewById(R.id.header);
        list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        fab = findViewById(R.id.add);
        list.setLayoutManager(new LinearLayoutManager(this));
        setup(title);
    }

    protected void useScroll(String title) {
        setContentView(R.layout.activity_scroll);
        content = findViewById(R.id.content);
        setup(title);
    }

    private void setup(String title) {
        setTitle(title);
        bottom = findViewById(R.id.bottom);
        refresh = findViewById(R.id.refresh);
        refresh.setOnRefreshListener(this::load);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    protected void every(int ms) {
        repeatMs = ms;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repeatMs > 0) {
            handler.post(repeater);
        } else {
            load();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(repeater);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    protected <T> void call(Call<T> call, ApiClient.Ok<T> ok) {
        call(call, ok, (message, status) -> {
            if (status == 0) {
                toast(message);
            } else {
                Ui.alert(this, message);
            }
        });
    }

    protected <T> void call(Call<T> call, ApiClient.Ok<T> ok, ApiClient.Fail fail) {
        ApiClient.send(call, data -> {
            if (alive()) {
                stopRefreshing();
                ok.on(data);
            }
        }, (message, status) -> {
            if (alive()) {
                stopRefreshing();
                fail.on(message, status);
            }
        });
    }

    protected boolean alive() {
        return !isFinishing() && !isDestroyed();
    }

    protected void stopRefreshing() {
        if (refresh != null) {
            refresh.setRefreshing(false);
        }
    }

    protected void toast(String message) {
        Ui.toast(this, message);
    }

    protected void showEmpty(boolean isEmpty, String text) {
        empty.setText(text);
        empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }

    protected void setTabs(String[] labels, IntConsumer onSelect) {
        tabs.removeAllTabs();
        for (String label : labels) {
            tabs.addTab(tabs.newTab().setText(label));
        }
        tabs.setTabMode(labels.length > 3 ? TabLayout.MODE_SCROLLABLE : TabLayout.MODE_FIXED);
        tabs.setVisibility(View.VISIBLE);
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                onSelect.accept(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    protected void showFab(String text, Runnable onClick) {
        fab.setText(text);
        fab.setOnClickListener(v -> onClick.run());
        fab.setVisibility(View.VISIBLE);
    }

    protected void addHeader(View... views) {
        for (View v : views) {
            if (v != null) {
                header.addView(v);
            }
        }
        header.setVisibility(View.VISIBLE);
    }

    protected void setBottom(View... views) {
        bottom.removeAllViews();
        for (View v : views) {
            if (v != null) {
                bottom.addView(v);
            }
        }
        bottom.setVisibility(bottom.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    protected Account.User me() {
        return Session.user();
    }

    protected boolean can(String... perms) {
        return Session.can(perms);
    }
}
