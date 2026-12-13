package org.hundredgram.ui;

import android.text.TextUtils;

import org.hundredgram.HundredGramConfig;
import org.hundredgram.features.update.Updater;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

/** «Доступно обновление» as a native Telegram dialog. */
public final class UpdateAlert {

    private static final int MAX_NOTES = 1500;

    private UpdateAlert() {
    }

    /** Auto-check result: shown on top of whatever screen is open. */
    public static void show(Updater.Release release) {
        BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (fragment != null) {
            show(fragment, release);
        }
    }

    public static void show(BaseFragment fragment, Updater.Release release) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        String notes = release.getNotes() == null ? "" : release.getNotes().trim();
        // GitHub release notes are Markdown: drop the heaviest markup for a plain dialog
        notes = notes.replaceAll("(?m)^#+\\s*", "").replace("**", "").replace("`", "");
        if (notes.length() > MAX_NOTES) {
            notes = notes.substring(0, MAX_NOTES).trim() + "…";
        }
        StringBuilder message = new StringBuilder();
        message.append(LocaleController.formatString(R.string.HgUpdateVersions, Updater.INSTANCE.getCurrentVersion(), release.getVersion()));
        if (release.getApkSize() > 0) {
            message.append(" · ").append(AndroidUtilities.formatFileSize(release.getApkSize()));
        }
        if (!TextUtils.isEmpty(notes)) {
            message.append("\n\n").append(notes);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.HgUpdateAvailable));
        builder.setMessage(message.toString());
        builder.setPositiveButton(LocaleController.getString(R.string.HgUpdateDownload), (dialog, which) -> {
            String url = release.getApkUrl() != null ? release.getApkUrl() : release.getPageUrl();
            Browser.openUrl(fragment.getParentActivity(), url);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.HgUpdateLater), null);
        builder.setNeutralButton(LocaleController.getString(R.string.HgUpdateSkip), (dialog, which) ->
                HundredGramConfig.INSTANCE.setUpdateSkippedVersion(release.getVersion()));
        fragment.showDialog(builder.create());
    }

    /** "Check for updates" button: shows progress, then the dialog or a bulletin. */
    public static void checkNow(BaseFragment fragment, Runnable onFinished) {
        Updater.INSTANCE.check(result -> {
            if (onFinished != null) {
                onFinished.run();
            }
            if (fragment.getParentActivity() == null) {
                return kotlin.Unit.INSTANCE;
            }
            if (result instanceof Updater.Result.Available) {
                show(fragment, ((Updater.Result.Available) result).getRelease());
            } else if (result instanceof Updater.Result.Failed) {
                BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.HgUpdateFailed)).show();
            } else {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.HgUpdateLatest)).show();
            }
            return kotlin.Unit.INSTANCE;
        });
    }
}
