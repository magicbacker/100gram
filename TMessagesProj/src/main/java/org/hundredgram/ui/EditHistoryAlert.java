package org.hundredgram.ui;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.hundredgram.db.MessageEdit;
import org.hundredgram.features.antirecall.AntiRecall;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/** «История правок»: every earlier text of a message, oldest first, then the current one. */
public final class EditHistoryAlert {

    private EditHistoryAlert() {
    }

    public static void show(BaseFragment fragment, MessageObject messageObject) {
        if (fragment == null || messageObject == null || fragment.getParentActivity() == null) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        final long dialogId = messageObject.getDialogId();
        final int messageId = messageObject.getId();
        final String current = messageObject.messageOwner != null ? messageObject.messageOwner.message : null;
        AntiRecall.INSTANCE.runIo(() -> {
            List<MessageEdit> history = AntiRecall.INSTANCE.editHistory(account, dialogId, messageId);
            AndroidUtilities.runOnUIThread(() -> present(fragment, history, current));
        });
    }

    private static void present(BaseFragment fragment, List<MessageEdit> history, String current) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, LocaleController.getInstance().getCurrentLocale());

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < history.size(); i++) {
            MessageEdit edit = history.get(i);
            String header = LocaleController.formatString(R.string.HgEditHistoryVersion, i + 1, format.format(new Date(edit.getEditDate() * 1000L)));
            addEntry(context, resourcesProvider, list, header, edit.getOldText(), i == 0);
        }
        addEntry(context, resourcesProvider, list, LocaleController.getString(R.string.HgEditHistoryCurrent), current, history.isEmpty());

        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);

        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.HgEditHistoryTitle));
        builder.setView(scroll);
        builder.setPositiveButton(LocaleController.getString(R.string.Close), null);
        fragment.showDialog(builder.create());
    }

    private static void addEntry(Context context, Theme.ResourcesProvider resourcesProvider, LinearLayout list, String header, String text, boolean first) {
        TextView title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlue2, resourcesProvider));
        title.setText(header);
        list.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, first ? 8 : 18, 24, 0));

        TextView body = new TextView(context);
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        body.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        body.setTextIsSelectable(true);
        if (TextUtils.isEmpty(text)) {
            body.setText(LocaleController.getString(R.string.HgEditHistoryEmpty));
            body.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider));
        } else {
            body.setText(text);
        }
        list.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 0));
    }
}
