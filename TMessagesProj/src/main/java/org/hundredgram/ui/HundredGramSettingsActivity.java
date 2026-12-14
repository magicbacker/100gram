package org.hundredgram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;

import org.hundredgram.HundredGram;
import org.hundredgram.HundredGramConfig;
import org.hundredgram.db.DeletedMessage;
import org.hundredgram.db.HundredGramDatabase;
import org.hundredgram.db.IceboxEntry;
import org.hundredgram.db.Snippet;
import org.hundredgram.features.antirecall.AntiRecall;
import org.hundredgram.features.applock.AppLock;
import org.hundredgram.features.backup.SettingsBackup;
import org.hundredgram.features.filters.FilterRules;
import org.hundredgram.features.filters.MessageFilters;
import org.hundredgram.features.duress.Duress;
import org.hundredgram.features.icebox.Icebox;
import org.hundredgram.features.soberlock.SoberLock;
import org.hundredgram.features.toast.ToastEngine;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.AppIconsSelectorCell;
import org.telegram.ui.Cells.UserCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.DialogsActivity;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/**
 * «100gram» settings, built from the same native Telegram/Nekogram list components as every
 * other settings screen (UniversalRecyclerView, TextCheckCell, HeaderCell, shadows, bulletins).
 * One class, several pages: {@link #PAGE_MAIN} lists the sections, the others edit them.
 */
public class HundredGramSettingsActivity extends BaseNekoSettingsActivity {

    public static final int PAGE_MAIN = 0;
    public static final int PAGE_GHOST = 1;
    public static final int PAGE_PROTECTION = 2;
    public static final int PAGE_SOBER = 3;
    public static final int PAGE_SNIPPETS = 4;
    public static final int PAGE_ICEBOX = 5;
    public static final int PAGE_RECALLED = 6;
    public static final int PAGE_FILTERS = 7;

    private static final int REQUEST_EXPORT = 1701;
    private static final int REQUEST_IMPORT = 1702;

    private static final int[] LOCK_TIMEOUTS_SEC = {0, 60, 5 * 60, 15 * 60, 60 * 60};
    private static final long[] ICE_DURATIONS_MS = {60 * 60 * 1000L, 8 * 60 * 60 * 1000L, 24 * 60 * 60 * 1000L, 7 * 24 * 60 * 60 * 1000L};

    /** Chat rows get ids from here on: CHAT_ROWS + index. */
    private static final int CHAT_ROWS = 10_000;
    private static final int SNIPPET_ROWS = 20_000;
    private static final int JOURNAL_ROWS = 30_000;
    private static final int JOURNAL_LIMIT = 300;
    private static final int[] RECALL_KEEP_DAYS = {0, 7, 30, 90};

    private final int page;

    // main
    private final int ghostPageRow = rowId++;
    private final int protectionPageRow = rowId++;
    private final int soberPageRow = rowId++;
    private final int snippetsPageRow = rowId++;
    private final int iceboxPageRow = rowId++;
    private final int filtersPageRow = rowId++;
    private final int exportRow = rowId++;
    private final int importRow = rowId++;
    private final int themesRow = rowId++;
    private final int commandsRow = rowId++;
    private final int sourceRow = rowId++;
    private final int releasesRow = rowId++;
    private final int updateCheckRow = rowId++;
    private final int updateAutoRow = rowId++;
    private boolean checkingUpdate;
    // ghost
    private final int ghostEnableRow = rowId++;
    private final int ghostOnlineRow = rowId++;
    private final int ghostTypingRow = rowId++;
    private final int ghostReadRow = rowId++;
    private final int ghostStoriesRow = rowId++;
    private final int ghostReadOnReplyRow = rowId++;
    private final int ghostAddChatRow = rowId++;
    private final int antiRecallRow = rowId++;
    private final int editHistoryRow = rowId++;
    private final int viewOnceRow = rowId++;
    private final int recallSkipOwnRow = rowId++;
    private final int recallSkipBotsRow = rowId++;
    private final int journalPageRow = rowId++;
    private final int recallSaveMediaRow = rowId++;
    private final int recallKeepRow = rowId++;
    // filters
    private final int filtersEnableRow = rowId++;
    private final int filtersEditRow = rowId++;
    private final int ignoreBlockedRow = rowId++;
    // journal
    private final int journalClearRow = rowId++;
    /** null while loading. */
    private List<DeletedMessage> journal;
    private boolean journalLoading;
    /** Journal rows whose saved photo / file exists (row ids from the database). */
    private final Set<Long> journalMedia = new HashSet<>();
    // protection
    private final int appLockRow = rowId++;
    private final int pinRow = rowId++;
    private final int biometricRow = rowId++;
    private final int lockTimeoutRow = rowId++;
    private final int duressRow = rowId++;
    private final int duressRemoveRow = rowId++;
    private final int duressAddChatRow = rowId++;
    private final int streamerRow = rowId++;
    private final int secureScreenRow = rowId++;
    // sober
    private final int soberManualRow = rowId++;
    private final int soberScheduleRow = rowId++;
    private final int soberFromRow = rowId++;
    private final int soberToRow = rowId++;
    private final int soberCallsRow = rowId++;
    private final int soberUnlockRow = rowId++;
    private final int soberAddChatRow = rowId++;
    // snippets
    private final int snippetsEnableRow = rowId++;
    private final int snippetAddRow = rowId++;
    // icebox
    private final int iceboxEnableRow = rowId++;
    private final int iceboxAddChatRow = rowId++;

    private FrameLayout topView;
    private AppIconsSelectorCell appIconsCell;

    /** Chat ids shown on the current page, in row order (row id = CHAT_ROWS + index). */
    private final ArrayList<Long> shownChats = new ArrayList<>();
    private final ArrayList<Integer> shownChatAccounts = new ArrayList<>();
    private final ArrayList<Snippet> shownSnippets = new ArrayList<>();

    private interface DialogPicked {
        void run(long dialogId);
    }

    public HundredGramSettingsActivity() {
        this(PAGE_MAIN);
    }

    public HundredGramSettingsActivity(int page) {
        super();
        this.page = page;
    }

    private static HundredGramConfig cfg() {
        return HundredGramConfig.INSTANCE;
    }

    // ---- view ---------------------------------------------------------------------------------

    @Override
    public View createView(Context context) {
        if (page == PAGE_MAIN) {
            topView = createTopView(context);
            appIconsCell = new AppIconsSelectorCell(context, this, currentAccount);
        }
        return super.createView(context);
    }

    private FrameLayout createTopView(Context context) {
        FrameLayout view = new FrameLayout(context);

        BackupImageView logoView = new BackupImageView(context);
        logoView.setImageDrawable(AppCompatResources.getDrawable(context, R.mipmap.ic_launcher));
        view.addView(logoView, LayoutHelper.createFrame(90, 90, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 26, 0, 0));

        TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine();
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setText(LocaleController.getString(R.string.HgSettings));
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        view.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 126.333f, 0, 0));

        TextView subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setSingleLine();
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setText(LocaleController.formatString(R.string.HgVersion, BuildConfig.VERSION_NAME, HundredGram.AUTHOR));
        ThemeBind.textColor(subtitleView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        view.addView(subtitleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 156, 0, 0));
        return view;
    }

    @Override
    protected boolean needActionBarPadding() {
        return page != PAGE_MAIN;
    }

    @Override
    protected String getActionBarTitle() {
        switch (page) {
            case PAGE_GHOST:
                return LocaleController.getString(R.string.HgGhost);
            case PAGE_PROTECTION:
                return LocaleController.getString(R.string.HgProtection);
            case PAGE_SOBER:
                return LocaleController.getString(R.string.HgSober);
            case PAGE_SNIPPETS:
                return LocaleController.getString(R.string.HgSnippets);
            case PAGE_ICEBOX:
                return LocaleController.getString(R.string.HgIcebox);
            case PAGE_RECALLED:
                return LocaleController.getString(R.string.HgRecalledJournal);
            case PAGE_FILTERS:
                return LocaleController.getString(R.string.HgFilters);
            default:
                return LocaleController.getString(R.string.HgSettings);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    private void refresh() {
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    // ---- items --------------------------------------------------------------------------------

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        shownChats.clear();
        shownChatAccounts.clear();
        shownSnippets.clear();
        switch (page) {
            case PAGE_GHOST:
                fillGhost(items);
                break;
            case PAGE_PROTECTION:
                fillProtection(items);
                break;
            case PAGE_SOBER:
                fillSober(items);
                break;
            case PAGE_SNIPPETS:
                fillSnippets(items);
                break;
            case PAGE_ICEBOX:
                fillIcebox(items);
                break;
            case PAGE_RECALLED:
                fillJournal(items);
                break;
            case PAGE_FILTERS:
                fillFilters(items);
                break;
            default:
                fillMain(items);
                break;
        }
    }

    private static String onOff(boolean on) {
        return LocaleController.getString(on ? R.string.HgOn : R.string.HgOff);
    }

    private void fillMain(ArrayList<UItem> items) {
        if (topView != null) {
            items.add(UItem.asCustomShadow(topView, 188));
        }
        items.add(UItem.asButton(ghostPageRow, R.drawable.msg_stories_stealth, LocaleController.getString(R.string.HgGhost), onOff(cfg().getGhostMode())));
        items.add(UItem.asButton(protectionPageRow, R.drawable.menu_privacy, LocaleController.getString(R.string.HgProtection), onOff(AppLock.INSTANCE.isEnabled())));
        items.add(UItem.asButton(soberPageRow, R.drawable.menu_premium_clock, LocaleController.getString(R.string.HgSober), onOff(SoberLock.INSTANCE.isActiveNow(System.currentTimeMillis()))));
        items.add(UItem.asButton(snippetsPageRow, R.drawable.menu_quickreply, LocaleController.getString(R.string.HgSnippets), String.valueOf(snippets().size())));
        items.add(UItem.asButton(iceboxPageRow, R.drawable.msg_archive, LocaleController.getString(R.string.HgIcebox), String.valueOf(Icebox.INSTANCE.entries().size())));
        items.add(UItem.asButton(filtersPageRow, R.drawable.msg_block2, LocaleController.getString(R.string.HgFilters), onOff(cfg().getMessageFiltersEnabled())));
        items.add(UItem.asShadow(null));

        if (appIconsCell != null) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.HgAppIcon)));
            items.add(UItem.asCustom(appIconsCell));
            items.add(UItem.asButtonSubtext(themesRow, R.drawable.msg_palette, LocaleController.getString(R.string.HgThemes), LocaleController.getString(R.string.HgThemesInfo)));
            items.add(UItem.asShadow(null));
        }

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgBackup)));
        items.add(UItem.asButton(exportRow, R.drawable.msg_shareout, LocaleController.getString(R.string.HgBackupExport)));
        items.add(UItem.asButton(importRow, R.drawable.msg_download, LocaleController.getString(R.string.HgBackupImport)));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgBackupAbout)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgAbout)));
        items.add(UItem.asButton(commandsRow, R.drawable.msg_help, LocaleController.getString(R.string.HgLocalCommands)));
        items.add(UItem.asButton(sourceRow, R.drawable.msg_link, LocaleController.getString(R.string.HgSourceCode), "GitHub"));
        items.add(UItem.asButton(releasesRow, R.drawable.msg_download, LocaleController.getString(R.string.HgReleases)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgUpdates)));
        items.add(UItem.asButton(updateCheckRow, R.drawable.msg_retry, checkingUpdate ? LocaleController.getString(R.string.HgUpdateChecking) : LocaleController.getString(R.string.HgUpdateCheck), org.hundredgram.features.update.Updater.INSTANCE.getCurrentVersion()));
        items.add(UItem.asCheck(updateAutoRow, LocaleController.getString(R.string.HgUpdateAuto)).setChecked(cfg().getUpdateAutoCheck()));
        items.add(UItem.asShadow("100gram © 2026 " + HundredGram.AUTHOR + " · GPLv2"));
    }

    private void fillGhost(ArrayList<UItem> items) {
        boolean on = cfg().getGhostMode();
        items.add(UItem.asCheck(ghostEnableRow, LocaleController.getString(R.string.HgGhostEnable)).setChecked(on));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgGhostAbout)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgGhostWhat)));
        items.add(UItem.asCheck(ghostOnlineRow, LocaleController.getString(R.string.HgGhostHideOnline)).setChecked(cfg().getGhostHideOnline()).setEnabled(on));
        items.add(UItem.asCheck(ghostTypingRow, LocaleController.getString(R.string.HgGhostHideTyping)).setChecked(cfg().getGhostHideTyping()).setEnabled(on));
        items.add(UItem.asCheck(ghostReadRow, LocaleController.getString(R.string.HgGhostHideRead)).setChecked(cfg().getGhostHideRead()).setEnabled(on));
        items.add(UItem.asCheck(ghostStoriesRow, LocaleController.getString(R.string.HgGhostHideStories)).setChecked(cfg().getGhostHideStoryViews()).setEnabled(on));
        items.add(UItem.asCheck(ghostReadOnReplyRow, LocaleController.getString(R.string.HgGhostReadOnReply), LocaleController.getString(R.string.HgGhostReadOnReplyInfo))
                .setChecked(cfg().getGhostReadOnReply()).setEnabled(on && cfg().getGhostHideRead()));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgGhostWhitelist)));
        items.add(UItem.asButton(ghostAddChatRow, R.drawable.msg_add, LocaleController.getString(R.string.HgAddChat)).accent());
        addChats(items, new ArrayList<>(cfg().getGhostWhitelist()), currentAccount);
        items.add(UItem.asShadow(AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgGhostWhitelistAbout))));

        items.add(UItem.asHeader("Anti-Recall"));
        boolean recallOn = cfg().getAntiRecall();
        items.add(UItem.asCheck(antiRecallRow, LocaleController.getString(R.string.HgAntiRecall), LocaleController.getString(R.string.HgAntiRecallInfo)).setChecked(recallOn));
        items.add(UItem.asCheck(recallSkipOwnRow, LocaleController.getString(R.string.HgAntiRecallSkipOwn), LocaleController.getString(R.string.HgAntiRecallSkipOwnInfo))
                .setChecked(cfg().getAntiRecallSkipOwn()).setEnabled(recallOn));
        items.add(UItem.asCheck(recallSkipBotsRow, LocaleController.getString(R.string.HgAntiRecallSkipBots)).setChecked(cfg().getAntiRecallSkipBots()).setEnabled(recallOn));
        items.add(UItem.asCheck(recallSaveMediaRow, LocaleController.getString(R.string.HgAntiRecallSaveMedia), LocaleController.getString(R.string.HgAntiRecallSaveMediaInfo))
                .setChecked(cfg().getAntiRecallSaveMedia()).setEnabled(recallOn));
        items.add(TextSettingsCellFactory.of(recallKeepRow, LocaleController.getString(R.string.HgAntiRecallKeep), keepDaysText(cfg().getAntiRecallKeepDays())));
        items.add(UItem.asButton(journalPageRow, R.drawable.msg_delete, LocaleController.getString(R.string.HgRecalledJournal)));
        items.add(UItem.asCheck(editHistoryRow, LocaleController.getString(R.string.HgEditHistory), LocaleController.getString(R.string.HgEditHistoryInfo)).setChecked(cfg().getKeepEditHistory()));
        items.add(UItem.asCheck(viewOnceRow, LocaleController.getString(R.string.HgKeepViewOnce), LocaleController.getString(R.string.HgKeepViewOnceInfo)).setChecked(cfg().getKeepViewOnce()));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgAntiRecallAbout)));
    }

    private void fillProtection(ArrayList<UItem> items) {
        boolean hasPin = cfg().getPinHash() != null;
        boolean lockOn = AppLock.INSTANCE.isEnabled();
        items.add(UItem.asCheck(appLockRow, LocaleController.getString(R.string.HgAppLock),
                LocaleController.getString(hasPin ? R.string.HgAppLockOn : R.string.HgAppLockNoPin)).setChecked(lockOn));
        items.add(TextSettingsCellFactory.of(pinRow, LocaleController.getString(hasPin ? R.string.HgPinChange : R.string.HgPinSet)).accent());
        items.add(UItem.asCheck(biometricRow, LocaleController.getString(R.string.HgBiometric)).setChecked(cfg().getAppLockBiometric()).setEnabled(lockOn));
        items.add(TextSettingsCellFactory.of(lockTimeoutRow, LocaleController.getString(R.string.HgLockTimeout), lockTimeoutText(cfg().getAppLockTimeoutSec())).setEnabled(lockOn));
        items.add(UItem.asShadow(null));

        boolean hasDuress = cfg().getDuressHash() != null;
        items.add(UItem.asHeader(LocaleController.getString(R.string.HgDuress)));
        items.add(TextSettingsCellFactory.of(duressRow, LocaleController.getString(R.string.HgDuress),
                LocaleController.getString(hasDuress ? R.string.HgDuressSet : R.string.HgDuressNotSet)).setEnabled(hasPin));
        if (hasDuress) {
            items.add(TextSettingsCellFactory.of(duressRemoveRow, LocaleController.getString(R.string.HgDuressRemove)).red());
        }
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgDuressChats)));
        items.add(UItem.asButton(duressAddChatRow, R.drawable.msg_add, LocaleController.getString(R.string.HgAddChat)).accent());
        addChats(items, Duress.INSTANCE.markedDialogs(currentAccount), currentAccount);
        items.add(UItem.asShadow(AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgDuressAbout))));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgScreen)));
        items.add(UItem.asCheck(streamerRow, LocaleController.getString(R.string.HgStreamer), LocaleController.getString(R.string.HgStreamerInfo)).setChecked(cfg().getStreamerMode()));
        items.add(UItem.asCheck(secureScreenRow, LocaleController.getString(R.string.HgSecureScreen)).setChecked(cfg().getSecureScreen()));
        items.add(UItem.asShadow(null));
    }

    private void fillSober(ArrayList<UItem> items) {
        boolean schedule = cfg().getSoberScheduleEnabled();
        items.add(UItem.asCheck(soberManualRow, LocaleController.getString(R.string.HgSoberManual)).setChecked(cfg().getSoberManual()));
        items.add(UItem.asCheck(soberScheduleRow, LocaleController.getString(R.string.HgSoberSchedule),
                formatMinute(cfg().getSoberStartMinute()) + " – " + formatMinute(cfg().getSoberEndMinute())).setChecked(schedule));
        items.add(TextSettingsCellFactory.of(soberFromRow, LocaleController.getString(R.string.HgSoberFrom), formatMinute(cfg().getSoberStartMinute())).setEnabled(schedule));
        items.add(TextSettingsCellFactory.of(soberToRow, LocaleController.getString(R.string.HgSoberTo), formatMinute(cfg().getSoberEndMinute())).setEnabled(schedule));
        items.add(UItem.asCheck(soberCallsRow, LocaleController.getString(R.string.HgSoberBlockCalls)).setChecked(cfg().getSoberBlockCalls()));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgSoberAbout)));

        long now = System.currentTimeMillis();
        long unlockedUntil = cfg().getSoberUnlockedUntil();
        boolean active = SoberLock.INSTANCE.isActiveNow(now);
        boolean wouldBeActive = cfg().getSoberManual() || schedule;
        String unlockValue = unlockedUntil > now ? LocaleController.formatString(R.string.HgSoberUnlockedUntil, formatClock(unlockedUntil)) : null;
        items.add(TextSettingsCellFactory.of(soberUnlockRow, LocaleController.getString(R.string.HgSoberUnlockEarly), unlockValue).accent().setEnabled(active));
        items.add(UItem.asShadow(active ? LocaleController.getString(R.string.HgSoberActiveNow) : (wouldBeActive && unlockValue != null ? unlockValue : null)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgSoberChats)));
        items.add(UItem.asButton(soberAddChatRow, R.drawable.msg_add, LocaleController.getString(R.string.HgAddChat)).accent());
        addChats(items, new ArrayList<>(cfg().getSoberDialogs()), currentAccount);
        items.add(UItem.asShadow(AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgSoberChatsAll))));
    }

    private void fillSnippets(ArrayList<UItem> items) {
        items.add(UItem.asCheck(snippetsEnableRow, LocaleController.getString(R.string.HgSnippetsEnable)).setChecked(cfg().getToastEnabled()));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgSnippetsAbout)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgSnippets)));
        items.add(UItem.asButton(snippetAddRow, R.drawable.msg_add, LocaleController.getString(R.string.HgSnippetAdd)).accent());
        List<Snippet> list = snippets();
        for (int i = 0; i < list.size(); i++) {
            Snippet s = list.get(i);
            shownSnippets.add(s);
            items.add(TextDetailSettingsCellFactory.of(SNIPPET_ROWS + i, s.getTrigger(), s.getTemplate()));
        }
        items.add(UItem.asShadow(null));
    }

    private void fillIcebox(ArrayList<UItem> items) {
        items.add(UItem.asCheck(iceboxEnableRow, LocaleController.getString(R.string.HgIceboxEnable)).setChecked(cfg().getIceboxEnabled()));
        items.add(UItem.asShadow(LocaleController.getString(R.string.HgIceboxAbout)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.HgIceboxFrozen)));
        items.add(UItem.asButton(iceboxAddChatRow, R.drawable.msg_add, LocaleController.getString(R.string.HgAddChat)).accent());
        List<IceboxEntry> entries = Icebox.INSTANCE.entries();
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (IceboxEntry e : entries) {
            int index = shownChats.size();
            shownChats.add(e.getDialogId());
            shownChatAccounts.add(e.getAccount());
            String status = LocaleController.formatString(R.string.HgIceboxReturns, format.format(new Date(e.getUnfreezeAt())));
            items.add(ChatCellFactory.of(CHAT_ROWS + index, e.getAccount(), e.getDialogId(), status));
        }
        items.add(UItem.asShadow(entries.isEmpty() ? AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgIceboxEmpty)) : null));
    }

    private void fillFilters(ArrayList<UItem> items) {
        boolean on = cfg().getMessageFiltersEnabled();
        FilterRules rules = MessageFilters.INSTANCE.current();
        items.add(UItem.asCheck(filtersEnableRow, LocaleController.getString(R.string.HgFiltersEnable)).setChecked(on));
        items.add(TextSettingsCellFactory.of(filtersEditRow, LocaleController.getString(R.string.HgFiltersEdit), String.valueOf(rules.getSize())).setEnabled(on));
        String about = LocaleController.getString(R.string.HgFiltersAbout);
        if (!rules.getInvalidLines().isEmpty()) {
            about = LocaleController.formatString(R.string.HgFiltersInvalid, TextUtils.join(", ", rules.getInvalidLines())) + "\n\n" + about;
        }
        items.add(UItem.asShadow(AndroidUtilities.replaceTags(about)));
        items.add(UItem.asCheck(ignoreBlockedRow, LocaleController.getString(R.string.IgnoreBlocked), LocaleController.getString(R.string.IgnoreBlockedAbout))
                .setChecked(tw.nekomimi.nekogram.NekoConfig.ignoreBlocked));
        items.add(UItem.asShadow(null));
    }

    private void editFilters() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.HgFiltersEdit));
        builder.setMessage(LocaleController.getString(R.string.HgFiltersHint));
        org.telegram.ui.Components.EditTextBoldCursor input = HgAlerts.createInput(context, resourcesProvider, LocaleController.getString(R.string.HgFiltersPlaceholder), false);
        input.setText(cfg().getMessageFilters());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMaxLines(10);
        input.setSingleLine(false);
        builder.setView(input);
        builder.setCustomViewOffset(12);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            cfg().setMessageFilters(input.getText() == null ? "" : input.getText().toString());
            refresh();
        });
        AlertDialog dialog = builder.create();
        showDialog(dialog);
        input.requestFocus();
        input.setSelection(input.length());
    }

    private void exportSettings() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "100gram-settings.json");
        try {
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (Exception e) {
            BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.HgBackupFailed)).show();
        }
    }

    private void importSettings() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (Exception e) {
            BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.HgBackupFailed)).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if ((requestCode != REQUEST_EXPORT && requestCode != REQUEST_IMPORT) || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        Context context = ApplicationLoader.applicationContext;
        boolean export = requestCode == REQUEST_EXPORT;
        Utilities.globalQueue.postRunnable(() -> {
            int restored = -1;
            boolean ok;
            try {
                if (export) {
                    try (java.io.OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                        out.write(SettingsBackup.INSTANCE.export().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                } else {
                    String json;
                    try (java.io.InputStream in = context.getContentResolver().openInputStream(uri)) {
                        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                        byte[] chunk = new byte[8192];
                        int n;
                        while ((n = in.read(chunk)) > 0 && buffer.size() < 4 * 1024 * 1024) {
                            buffer.write(chunk, 0, n);
                        }
                        json = buffer.toString("UTF-8");
                    }
                    restored = SettingsBackup.INSTANCE.importSettings(json);
                }
                ok = true;
            } catch (Exception e) {
                org.telegram.messenger.FileLog.e(e);
                ok = false;
            }
            boolean success = ok;
            int count = restored;
            AndroidUtilities.runOnUIThread(() -> {
                if (!success) {
                    BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(export ? R.string.HgBackupFailed : R.string.HgBackupBadFile)).show();
                } else if (export) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.HgBackupExported)).show();
                } else {
                    ToastEngine.INSTANCE.invalidate();
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.formatString(R.string.HgBackupImported, count)).show();
                    refresh();
                }
            });
        });
    }

    private void fillJournal(ArrayList<UItem> items) {
        if (journal == null) {
            loadJournal();
            items.add(UItem.asShadow(LocaleController.getString(R.string.Loading)));
            return;
        }
        if (journal.isEmpty()) {
            items.add(UItem.asShadow(AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgRecalledEmpty))));
            return;
        }
        items.add(UItem.asButton(journalClearRow, R.drawable.msg_clear, LocaleController.getString(R.string.HgRecalledClear)).red());
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(LocaleController.formatString(R.string.HgRecalledCount, journal.size())));
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (int i = 0; i < journal.size(); i++) {
            DeletedMessage m = journal.get(i);
            String body = journalText(m);
            String status = format.format(new Date(m.getDeletedAt())) + (journalMedia.contains(m.getId()) ? " · 📎" : "") + (TextUtils.isEmpty(body) ? "" : " · " + body);
            items.add(ChatCellFactory.of(JOURNAL_ROWS + i, m.getAccount(), m.getDialogId(), status));
        }
        items.add(UItem.asShadow(journal.size() >= JOURNAL_LIMIT
                ? LocaleController.formatString(R.string.HgRecalledLimit, JOURNAL_LIMIT) : null));
    }

    private static String keepDaysText(int days) {
        if (days <= 0) {
            return LocaleController.getString(R.string.KeepMediaForever);
        } else if (days % 30 == 0) {
            return LocaleController.formatPluralString("Months", days / 30);
        } else if (days % 7 == 0) {
            return LocaleController.formatPluralString("Weeks", days / 7);
        }
        return LocaleController.formatPluralString("Days", days);
    }

    private static String journalText(DeletedMessage m) {
        String text = m.getText();
        if (!TextUtils.isEmpty(text)) {
            text = text.replace('\n', ' ').trim();
            return text.length() > 120 ? text.substring(0, 120) + "…" : text;
        }
        String type = m.getMediaType();
        if (type == null) {
            return null;
        }
        if (type.contains("Photo")) {
            return LocaleController.getString(R.string.AttachPhoto);
        } else if (type.contains("Document")) {
            return LocaleController.getString(R.string.AttachDocument);
        } else if (type.contains("Geo") || type.contains("Venue")) {
            return LocaleController.getString(R.string.AttachLocation);
        } else if (type.contains("Contact")) {
            return LocaleController.getString(R.string.AttachContact);
        } else if (type.contains("Poll")) {
            return LocaleController.getString(R.string.Poll);
        }
        return LocaleController.getString(R.string.HgRecalledMedia);
    }

    private void loadJournal() {
        if (journalLoading) {
            return;
        }
        journalLoading = true;
        AntiRecall.INSTANCE.runIo(() -> {
            List<DeletedMessage> list = AntiRecall.INSTANCE.journal(JOURNAL_LIMIT);
            Set<Long> withMedia = new HashSet<>();
            for (DeletedMessage m : list) {
                if (m.getMediaPath() != null && new java.io.File(m.getMediaPath()).exists()) {
                    withMedia.add(m.getId());
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                journalMedia.clear();
                journalMedia.addAll(withMedia);
                journal = list;
                journalLoading = false;
                refresh();
            });
        });
    }

    private void onJournalClick(View view, DeletedMessage m) {
        if (!journalMedia.contains(m.getId())) {
            openJournalEntry(m);
            return;
        }
        java.io.File file = new java.io.File(m.getMediaPath());
        boolean photo = m.getMediaType() != null && m.getMediaType().contains("Photo");
        ItemOptions options = ItemOptions.makeOptions(this, view).setScrimViewBackground(listView.getClipBackground(view));
        options.add(R.drawable.msg_message, LocaleController.getString(R.string.HgRecalledOpenChat), () -> openJournalEntry(m));
        options.add(R.drawable.msg_openin, LocaleController.getString(R.string.OpenFile), () ->
                AndroidUtilities.openForView(file, file.getName(), null, getParentActivity(), resourcesProvider, false));
        options.add(R.drawable.msg_download, LocaleController.getString(photo ? R.string.SaveToGallery : R.string.SaveToDownloads), () -> {
            String name = file.getName();
            String mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                    name.lastIndexOf('.') >= 0 ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "");
            boolean video = mime != null && mime.startsWith("video/");
            org.telegram.messenger.MediaController.saveFile(file.getAbsolutePath(), getParentActivity(), photo || video ? (video ? 1 : 0) : 2, photo || video ? null : name, mime, uri -> AndroidUtilities.runOnUIThread(() ->
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.HgRecalledSaved)).show()));
        });
        options.setMinWidth(190).show();
    }

    private void openJournalEntry(DeletedMessage m) {
        if (m.getAccount() != currentAccount) {
            BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.HgRecalledOtherAccount)).show();
            return;
        }
        Bundle args = new Bundle();
        long dialogId = m.getDialogId();
        if (dialogId > 0) {
            args.putLong("user_id", dialogId);
        } else {
            args.putLong("chat_id", -dialogId);
        }
        args.putInt("message_id", m.getMessageId());
        presentFragment(new ChatActivity(args));
    }

    private void addChats(ArrayList<UItem> items, List<Long> dialogIds, int account) {
        for (Long dialogId : dialogIds) {
            if (dialogId == null) {
                continue;
            }
            int index = shownChats.size();
            shownChats.add(dialogId);
            shownChatAccounts.add(account);
            items.add(ChatCellFactory.of(CHAT_ROWS + index, account, dialogId, null));
        }
    }

    // ---- clicks -------------------------------------------------------------------------------

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (!item.enabled) {
            return;
        }
        int id = item.id;
        if (id >= JOURNAL_ROWS) {
            int index = id - JOURNAL_ROWS;
            if (journal != null && index < journal.size()) {
                onJournalClick(view, journal.get(index));
            }
            return;
        }
        if (id >= SNIPPET_ROWS) {
            int index = id - SNIPPET_ROWS;
            if (index < shownSnippets.size()) {
                HgAlerts.editSnippet(this, shownSnippets.get(index), this::refresh);
            }
            return;
        }
        if (id >= CHAT_ROWS) {
            int index = id - CHAT_ROWS;
            if (index < shownChats.size()) {
                onChatClick(view, shownChats.get(index), shownChatAccounts.get(index));
            }
            return;
        }

        // main
        if (id == ghostPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_GHOST));
        } else if (id == protectionPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_PROTECTION));
        } else if (id == soberPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_SOBER));
        } else if (id == snippetsPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_SNIPPETS));
        } else if (id == iceboxPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_ICEBOX));
        } else if (id == filtersPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_FILTERS));
        } else if (id == filtersEnableRow) {
            cfg().setMessageFiltersEnabled(!cfg().getMessageFiltersEnabled());
            refresh();
        } else if (id == filtersEditRow) {
            editFilters();
        } else if (id == ignoreBlockedRow) {
            tw.nekomimi.nekogram.NekoConfig.toggleIgnoreBlocked();
            refresh();
        } else if (id == exportRow) {
            exportSettings();
        } else if (id == importRow) {
            importSettings();
        } else if (id == journalPageRow) {
            presentFragment(new HundredGramSettingsActivity(PAGE_RECALLED));
        } else if (id == recallSkipOwnRow) {
            cfg().setAntiRecallSkipOwn(!cfg().getAntiRecallSkipOwn());
            refresh();
        } else if (id == recallSaveMediaRow) {
            cfg().setAntiRecallSaveMedia(!cfg().getAntiRecallSaveMedia());
            refresh();
        } else if (id == recallKeepRow) {
            ArrayList<String> entries = new ArrayList<>();
            int checked = 0;
            for (int i = 0; i < RECALL_KEEP_DAYS.length; i++) {
                entries.add(keepDaysText(RECALL_KEEP_DAYS[i]));
                if (RECALL_KEEP_DAYS[i] == cfg().getAntiRecallKeepDays()) {
                    checked = i;
                }
            }
            showPopup(entries, checked, item, view, i -> {
                cfg().setAntiRecallKeepDays(RECALL_KEEP_DAYS[i]);
                AntiRecall.INSTANCE.runIo(AntiRecall.INSTANCE::purgeExpired);
                journal = null;
                refresh();
            });
        } else if (id == recallSkipBotsRow) {
            cfg().setAntiRecallSkipBots(!cfg().getAntiRecallSkipBots());
            refresh();
        } else if (id == journalClearRow) {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourcesProvider);
            builder.setTitle(LocaleController.getString(R.string.HgRecalledClear));
            builder.setMessage(LocaleController.getString(R.string.HgRecalledClearInfo));
            builder.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> AntiRecall.INSTANCE.runIo(() -> {
                AntiRecall.INSTANCE.clearJournal();
                AndroidUtilities.runOnUIThread(() -> {
                    journal = null;
                    refresh();
                });
            }));
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            AlertDialog dialog = builder.create();
            showDialog(dialog);
            dialog.redPositive();
        } else if (id == themesRow || id == releasesRow) {
            Browser.openUrl(getParentActivity(), HundredGram.REPO_URL + "/releases/latest");
        } else if (id == updateCheckRow) {
            if (checkingUpdate) {
                return;
            }
            checkingUpdate = true;
            refresh();
            UpdateAlert.checkNow(this, () -> {
                checkingUpdate = false;
                refresh();
            });
        } else if (id == updateAutoRow) {
            cfg().setUpdateAutoCheck(!cfg().getUpdateAutoCheck());
            refresh();
        } else if (id == sourceRow) {
            Browser.openUrl(getParentActivity(), HundredGram.REPO_URL);
        } else if (id == commandsRow) {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourcesProvider);
            builder.setTitle(LocaleController.getString(R.string.HgLocalCommands));
            builder.setMessage(AndroidUtilities.replaceTags(LocaleController.getString(R.string.HgLocalCommandsAbout)));
            builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
            showDialog(builder.create());
        }

        // ghost
        else if (id == ghostEnableRow) {
            cfg().setGhostMode(!cfg().getGhostMode());
            refresh();
        } else if (id == ghostOnlineRow) {
            cfg().setGhostHideOnline(!cfg().getGhostHideOnline());
            refresh();
        } else if (id == ghostTypingRow) {
            cfg().setGhostHideTyping(!cfg().getGhostHideTyping());
            refresh();
        } else if (id == ghostReadRow) {
            cfg().setGhostHideRead(!cfg().getGhostHideRead());
            refresh();
        } else if (id == ghostStoriesRow) {
            cfg().setGhostHideStoryViews(!cfg().getGhostHideStoryViews());
            refresh();
        } else if (id == antiRecallRow) {
            cfg().setAntiRecall(!cfg().getAntiRecall());
            refresh();
        } else if (id == viewOnceRow) {
            cfg().setKeepViewOnce(!cfg().getKeepViewOnce());
            refresh();
        } else if (id == editHistoryRow) {
            cfg().setKeepEditHistory(!cfg().getKeepEditHistory());
            refresh();
        } else if (id == ghostReadOnReplyRow) {
            cfg().setGhostReadOnReply(!cfg().getGhostReadOnReply());
            refresh();
        } else if (id == ghostAddChatRow) {
            pickChat(dialogId -> {
                Set<Long> set = new HashSet<>(cfg().getGhostWhitelist());
                set.add(dialogId);
                cfg().setGhostWhitelist(set);
                refresh();
            });
        }

        // protection
        else if (id == appLockRow) {
            if (AppLock.INSTANCE.isEnabled()) {
                cfg().setAppLockEnabled(false);
                applyWindowPolicy();
                refresh();
            } else if (cfg().getPinHash() == null) {
                askRealPin(() -> {
                    cfg().setAppLockEnabled(true);
                    applyWindowPolicy();
                });
            } else {
                cfg().setAppLockEnabled(true);
                applyWindowPolicy();
                refresh();
            }
        } else if (id == pinRow) {
            askRealPin(null);
        } else if (id == biometricRow) {
            cfg().setAppLockBiometric(!cfg().getAppLockBiometric());
            refresh();
        } else if (id == lockTimeoutRow) {
            ArrayList<String> entries = new ArrayList<>();
            int checked = 0;
            for (int i = 0; i < LOCK_TIMEOUTS_SEC.length; i++) {
                entries.add(lockTimeoutText(LOCK_TIMEOUTS_SEC[i]));
                if (LOCK_TIMEOUTS_SEC[i] == cfg().getAppLockTimeoutSec()) {
                    checked = i;
                }
            }
            showPopup(entries, checked, item, view, i -> {
                cfg().setAppLockTimeoutSec(LOCK_TIMEOUTS_SEC[i]);
                refresh();
            });
        } else if (id == duressRow) {
            HgAlerts.askNewPin(this, LocaleController.getString(R.string.HgDuress), LocaleController.getString(R.string.HgDuressAbout), false, pin -> {
                if (AppLock.INSTANCE.isRealPin(pin)) {
                    BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.HgPinMismatch)).show();
                    return;
                }
                AppLock.INSTANCE.setDuressPin(pin);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.HgPinSaved)).show();
                refresh();
            });
        } else if (id == duressRemoveRow) {
            AppLock.INSTANCE.setDuressPin(null);
            refresh();
        } else if (id == duressAddChatRow) {
            pickChat(dialogId -> {
                Duress.INSTANCE.setSecret(currentAccount, dialogId, true);
                refresh();
            });
        } else if (id == streamerRow) {
            cfg().setStreamerMode(!cfg().getStreamerMode());
            applyWindowPolicy();
            refresh();
        } else if (id == secureScreenRow) {
            cfg().setSecureScreen(!cfg().getSecureScreen());
            applyWindowPolicy();
            refresh();
        }

        // sober
        else if (id == soberManualRow) {
            cfg().setSoberManual(!cfg().getSoberManual());
            refresh();
        } else if (id == soberScheduleRow) {
            cfg().setSoberScheduleEnabled(!cfg().getSoberScheduleEnabled());
            refresh();
        } else if (id == soberFromRow) {
            AlertsCreator.createTimePickerDialog(getParentActivity(), LocaleController.getString(R.string.HgSoberFrom), cfg().getSoberStartMinute(), 0, 24 * 60 - 1, time -> {
                cfg().setSoberStartMinute(time);
                refresh();
            });
        } else if (id == soberToRow) {
            AlertsCreator.createTimePickerDialog(getParentActivity(), LocaleController.getString(R.string.HgSoberTo), cfg().getSoberEndMinute(), 0, 24 * 60 - 1, time -> {
                cfg().setSoberEndMinute(time);
                refresh();
            });
        } else if (id == soberCallsRow) {
            cfg().setSoberBlockCalls(!cfg().getSoberBlockCalls());
            refresh();
        } else if (id == soberUnlockRow) {
            SoberQuizAlert.showQuiz(this, this::refresh);
        } else if (id == soberAddChatRow) {
            pickChat(dialogId -> {
                Set<Long> set = new HashSet<>(cfg().getSoberDialogs());
                set.add(dialogId);
                cfg().setSoberDialogs(set);
                refresh();
            });
        }

        // snippets
        else if (id == snippetsEnableRow) {
            cfg().setToastEnabled(!cfg().getToastEnabled());
            refresh();
        } else if (id == snippetAddRow) {
            HgAlerts.editSnippet(this, null, this::refresh);
        }

        // icebox
        else if (id == iceboxEnableRow) {
            Icebox.INSTANCE.setEnabled(!cfg().getIceboxEnabled());
            refresh();
        } else if (id == iceboxAddChatRow) {
            pickChat(this::askFreezeDuration);
        }
    }

    private void onChatClick(View view, long dialogId, int account) {
        ItemOptions options = ItemOptions.makeOptions(this, view).setScrimViewBackground(listView.getClipBackground(view));
        if (page == PAGE_ICEBOX) {
            options.add(R.drawable.msg_unarchive, LocaleController.getString(R.string.HgIceboxUnfreeze), () -> {
                Icebox.INSTANCE.unfreeze(account, dialogId);
                refresh();
            });
        } else {
            options.add(R.drawable.msg_delete, LocaleController.getString(R.string.HgRemoveChat), true, () -> {
                if (page == PAGE_GHOST) {
                    Set<Long> set = new HashSet<>(cfg().getGhostWhitelist());
                    set.remove(dialogId);
                    cfg().setGhostWhitelist(set);
                } else if (page == PAGE_SOBER) {
                    Set<Long> set = new HashSet<>(cfg().getSoberDialogs());
                    set.remove(dialogId);
                    cfg().setSoberDialogs(set);
                } else if (page == PAGE_PROTECTION) {
                    Duress.INSTANCE.setSecret(account, dialogId, false);
                }
                refresh();
            });
        }
        options.setMinWidth(190).show();
    }

    // ---- helpers ------------------------------------------------------------------------------

    private void pickChat(DialogPicked picked) {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("checkCanWrite", false);
        args.putBoolean("allowGlobalSearch", false);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_DEFAULT);
        DialogsActivity fragment = new DialogsActivity(args);
        fragment.setDelegate((f, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            f.finishFragment();
            for (MessagesStorage.TopicKey key : dids) {
                picked.run(key.dialogId);
            }
            return true;
        });
        presentFragment(fragment);
    }

    private void askFreezeDuration(long dialogId) {
        CharSequence[] titles = new CharSequence[]{
                LocaleController.getString(R.string.HgIceboxHour),
                LocaleController.getString(R.string.HgIcebox8Hours),
                LocaleController.getString(R.string.HgIceboxDay),
                LocaleController.getString(R.string.HgIceboxWeek),
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.HgIceboxFreezeFor));
        builder.setItems(titles, (dialog, which) -> {
            Icebox.INSTANCE.freeze(currentAccount, dialogId, ICE_DURATIONS_MS[which], null);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_archived, LocaleController.getString(R.string.HgIceboxFrozenToast)).show();
            refresh();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void askRealPin(Runnable afterSaved) {
        HgAlerts.askNewPin(this, LocaleController.getString(R.string.HgPinSet), null, false, pin -> {
            if (AppLock.INSTANCE.isDuressPin(pin)) {
                BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.HgPinMismatch)).show();
                return;
            }
            AppLock.INSTANCE.setPin(pin);
            if (afterSaved != null) {
                afterSaved.run();
            }
            BulletinFactory.of(this).createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.HgPinSaved)).show();
            refresh();
        });
    }

    private void applyWindowPolicy() {
        if (getParentActivity() != null) {
            HundredGram.INSTANCE.applyWindowPolicy(getParentActivity());
        }
    }

    private static List<Snippet> snippets() {
        return HundredGramDatabase.Companion.get(ApplicationLoader.applicationContext).getSnippets().all();
    }

    private static String lockTimeoutText(int seconds) {
        if (seconds <= 0) {
            return LocaleController.getString(R.string.HgLockTimeoutImmediately);
        }
        return LocaleController.formatString(R.string.HgLockTimeoutMinutes, Math.max(1, seconds / 60));
    }

    private static String formatMinute(int minute) {
        return String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60);
    }

    private static String formatClock(long timeMs) {
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(timeMs));
    }

    // ---- chat row -----------------------------------------------------------------------------

    /** A chat with avatar, like the exception lists in Telegram's own settings. */
    public static class ChatCellFactory extends UItem.UItemFactory<UserCell> {
        static {
            setup(new ChatCellFactory());
        }

        @Override
        public UserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            UserCell cell = new UserCell(context, 6, 0, false, resourcesProvider);
            cell.setSelfAsSavedMessages(true);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            UserCell cell = (UserCell) view;
            TLObject peer = MessagesController.getInstance(item.intValue).getUserOrChat(item.dialogId);
            CharSequence name = peer == null ? LocaleController.formatString(R.string.HgUnknownChat, item.dialogId) : null;
            cell.setData(peer, name, item.subtext, 0, divider);
        }

        public static UItem of(int id, int account, long dialogId, CharSequence status) {
            UItem item = UItem.ofFactory(ChatCellFactory.class);
            item.id = id;
            item.intValue = account;
            item.dialogId = dialogId;
            item.subtext = status;
            return item;
        }
    }
}
