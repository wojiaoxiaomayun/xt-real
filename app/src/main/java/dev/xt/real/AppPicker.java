package dev.xt.real;

import static dev.xt.real.Ui.*;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Keep the selection independent of filtering, scrolling and recycled rows. */
final class AppPicker extends BaseAdapter {
    private final Activity activity;
    private final Ui ui;
    private final ChoiceSheet sheet;
    private final PackageManager pm;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LruCache<String, Drawable> icons = new LruCache<>(48);
    private final Set<String> loadingIcons = new HashSet<>();
    private final Set<String> selected;
    private final List<App> visible = new ArrayList<>();
    private List<App> apps;
    private final EditText search;
    private final TextView allTab, selectedTab, empty;
    private final ListView list;
    private boolean selectedOnly;

    static final class App {
        final String name, pkg, keyword;
        final ResolveInfo info;
        App(String name, String pkg, ResolveInfo info) {
            this.name = name;
            this.pkg = pkg;
            this.info = info;
            keyword = (name + " " + pkg).toLowerCase(Locale.ROOT);
        }
    }

    AppPicker(Activity activity, Set<String> initial) {
        this(activity, initial, false);
    }

    AppPicker(Activity activity, Set<String> initial, boolean speech) {
        this.activity = activity;
        pm = activity.getPackageManager();
        selected = new HashSet<>(initial);
        sheet = new ChoiceSheet(activity, speech ? activity.getString(R.string.choose_read_apps) : activity.getString(R.string.choose_translate_apps));
        ui = sheet.ui;
        ui.add(sheet.body, ui.text(speech ? activity.getString(R.string.read_list_note)
                : activity.getString(R.string.translate_list_note), 12, ui.muted, false), 0);
        LinearLayout bar = ui.box(true);
        bar.setBackground(ui.shape(ui.bg, 15));
        bar.setPadding(ui.dp(14), 0, ui.dp(4), 0);
        ImageView icon = new ImageView(activity);
        icon.setImageResource(R.drawable.ic_search);
        icon.setColorFilter(ui.muted);
        bar.addView(icon, ui.dp(21), ui.dp(21));
        search = new EditText(activity);
        search.setId(android.R.id.edit);
        search.setSingleLine();
        search.setBackground(null);
        search.setTextSize(15);
        search.setTextColor(ui.ink);
        search.setHintTextColor(ui.muted);
        search.setHint(activity.getString(R.string.search_apps));
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setMinHeight(ui.dp(48));
        ui.pad(search, 10, 6);
        ui.expand(bar, search);
        TextView clear = ui.button("×", ui.muted, 0, () -> search.setText(""));
        clear.setContentDescription(activity.getString(R.string.clear_search));
        clear.setTextSize(20);
        clear.setVisibility(View.GONE);
        bar.addView(clear, ui.dp(44), ui.dp(44));
        ui.add(sheet.body, bar, 10);

        LinearLayout tabs = ui.box(true);
        allTab = ui.button(activity.getString(R.string.all_apps), ui.accent, 0, () -> filter(false));
        selectedTab = ui.button("", ui.muted, 0, () -> filter(true));
        ui.expand(tabs, allTab);
        ui.expand(tabs, selectedTab);
        ui.add(sheet.body, tabs, 10);

        FrameLayout results = new FrameLayout(activity);
        list = new ListView(activity);
        list.setId(android.R.id.list);
        list.setDivider(null);
        list.setAdapter(this);
        list.setOnItemClickListener((parent, view, position, id) -> {
            String pkg = getItem(position).pkg;
            if (!selected.add(pkg)) selected.remove(pkg);
            refresh();
        });
        results.addView(list, MATCH, MATCH);
        empty = ui.text("", 15, ui.muted, false);
        empty.setGravity(Gravity.CENTER);
        results.addView(empty, MATCH, MATCH);
        list.setEmptyView(empty);
        sheet.body.addView(results, new LinearLayout.LayoutParams(MATCH, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                filter(selectedOnly);
            }
        });
        sheet.dialog.setOnDismissListener(d -> worker.shutdownNow());
    }

    void show(Consumer<Set<String>> save) {
        refresh();
        sheet.show(true, () -> save.accept(new HashSet<>(selected)));
        if (apps != null) return;
        worker.execute(() -> {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Set<String> seen = new HashSet<>();
            seen.add(activity.getPackageName());
            List<App> found = new ArrayList<>();
            for (ResolveInfo info : pm.queryIntentActivities(intent, 0)) {
                if (Thread.currentThread().isInterrupted()) return;
                String pkg = info.activityInfo.packageName;
                if (info.activityInfo.exported && seen.add(pkg))
                    found.add(new App(info.loadLabel(pm).toString(), pkg, info));
            }
            Collator order = Collator.getInstance(activity.getResources().getConfiguration().getLocales().get(0));
            found.sort((a, b) -> order.compare(a.name, b.name));
            activity.runOnUiThread(() -> {
                if (sheet.dialog.isShowing()) bind(found);
            });
        });
    }

    void bind(List<App> entries) {
        apps = new ArrayList<>(entries);
        Set<String> available = new HashSet<>();
        for (App app : apps) available.add(app.pkg);
        selected.retainAll(available);
        // Pin existing choices once, without moving rows under the user's finger.
        apps.sort((a, b) -> Boolean.compare(selected.contains(b.pkg), selected.contains(a.pkg)));
        refresh();
    }

    private void filter(boolean only) {
        selectedOnly = only;
        refresh();
        list.setSelection(0);
    }

    private void refresh() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        if (apps != null) for (App app : apps) {
            if ((!selectedOnly || selected.contains(app.pkg)) && app.keyword.contains(query))
                visible.add(app);
        }
        empty.setText(apps == null ? activity.getString(R.string.loading_apps) : !query.isEmpty() ? activity.getString(R.string.no_matches)
                : selectedOnly ? activity.getString(R.string.no_selected) : activity.getString(R.string.no_apps));
        selectedTab.setText(activity.getString(R.string.selected_apps_count, selected.size()));
        styleTab(allTab, !selectedOnly);
        styleTab(selectedTab, selectedOnly);
        sheet.done.setEnabled(apps != null);
        sheet.done.setAlpha(apps == null ? .55f : 1f);
        notifyDataSetChanged();
    }

    private void styleTab(TextView tab, boolean active) {
        tab.setSelected(active);
        tab.setTextColor(active ? ui.accent : ui.muted);
        ui.touch(tab, active ? ui.tint : 0, 14);
    }

    @Override public int getCount() { return visible.size(); }
    @Override public App getItem(int position) { return visible.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override public View getView(int position, View convertView, ViewGroup parent) {
        Row row = convertView instanceof Row ? (Row) convertView : new Row();
        App app = getItem(position);
        row.name.setText(app.name);
        row.pkg.setText(app.pkg);
        sheet.check(row, row.mark, selected.contains(app.pkg), false);
        row.icon.setTag(app.pkg);
        Drawable cached = icons.get(app.pkg);
        if (cached != null) row.icon.setImageDrawable(cached);
        else row.icon.setImageDrawable(pm.getDefaultActivityIcon());
        if (cached == null && !worker.isShutdown() && loadingIcons.add(app.pkg)) {
            worker.execute(() -> {
                Drawable image = app.info.loadIcon(pm);
                activity.runOnUiThread(() -> {
                    loadingIcons.remove(app.pkg);
                    if (worker.isShutdown() || image == null) return;
                    icons.put(app.pkg, image);
                    ImageView target = list.findViewWithTag(app.pkg);
                    if (target != null) target.setImageDrawable(image);
                });
            });
        }
        return row;
    }

    private final class Row extends LinearLayout {
        final ImageView icon = new ImageView(activity), mark = new ImageView(activity);
        final TextView name = ui.text("", 16, ui.ink, true), pkg = ui.text("", 12, ui.muted, false);
        Row() {
            super(activity);
            setGravity(Gravity.CENTER_VERTICAL);
            ui.pad(this, 6, 12);
            addView(icon, ui.dp(42), ui.dp(42));
            LinearLayout labels = ui.box(false);
            ui.pad(labels, 14, 0);
            for (TextView line : new TextView[]{name, pkg}) {
                line.setSingleLine();
                line.setEllipsize(TextUtils.TruncateAt.END);
            }
            ui.add(labels, name, 0);
            ui.add(labels, pkg, 4);
            ui.expand(this, labels);
            addView(mark, ui.dp(22), ui.dp(22));
        }
    }
}
