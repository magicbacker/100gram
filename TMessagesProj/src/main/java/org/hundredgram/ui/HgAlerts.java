package org.hundredgram.ui;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;

import org.hundredgram.db.HundredGramDatabase;
import org.hundredgram.db.Snippet;
import org.hundredgram.db.SnippetDao;
import org.hundredgram.features.toast.ToastEngine;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

/** Telegram-styled dialogs used by the 100gram screens (no framework AlertDialogs). */
public final class HgAlerts {

    public interface StringCallback {
        void run(String value);
    }

    private HgAlerts() {
    }

    public static EditTextBoldCursor createInput(Context context, Theme.ResourcesProvider resourcesProvider, CharSequence hint, boolean singleLine) {
        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        editText.setHintText(hint);
        editText.setHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourcesProvider));
        editText.setHeaderHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader, resourcesProvider));
        editText.setTransformHintToHeader(true);
        editText.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourcesProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourcesProvider));
        editText.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        editText.setCursorSize(AndroidUtilities.dp(20));
        editText.setCursorWidth(1.5f);
        editText.setSingleLine(singleLine);
        editText.setFocusable(true);
        editText.setBackground(null);
        editText.setPadding(0, 0, 0, 0);
        return editText;
    }

    private static EditTextBoldCursor createPinInput(Context context, Theme.ResourcesProvider resourcesProvider, CharSequence hint) {
        EditTextBoldCursor editText = createInput(context, resourcesProvider, hint, true);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        return editText;
    }

    private static void fail(View view) {
        AndroidUtilities.shakeViewSpring(view, -6);
        BotWebViewVibrationEffect.APP_ERROR.vibrate();
    }

    /**
     * Asks for a new PIN twice (Telegram passcode style).
     *
     * @param allowEmpty when true, an empty first field means "remove" and returns "".
     */
    public static void askNewPin(BaseFragment fragment, CharSequence title, CharSequence message, boolean allowEmpty, StringCallback done) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(title);
        if (!TextUtils.isEmpty(message)) {
            builder.setMessage(AndroidUtilities.replaceTags(message.toString()));
        }
        builder.setCustomViewOffset(0);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        EditTextBoldCursor first = createPinInput(context, resourcesProvider, LocaleController.getString(R.string.HgPinNew));
        first.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        layout.addView(first, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 24, 20, 24, 0));

        EditTextBoldCursor second = createPinInput(context, resourcesProvider, LocaleController.getString(R.string.HgPinRepeat));
        second.setImeOptions(EditorInfo.IME_ACTION_DONE);
        layout.addView(second, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 24, 20, 24, 8));

        builder.setView(layout);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);
        first.requestFocus();
        AndroidUtilities.showKeyboard(first);

        View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (button != null) {
            button.setOnClickListener(v -> {
                String pin = first.getText() == null ? "" : first.getText().toString().trim();
                String repeat = second.getText() == null ? "" : second.getText().toString().trim();
                if (pin.isEmpty() && repeat.isEmpty() && allowEmpty) {
                    dialog.dismiss();
                    done.run("");
                    return;
                }
                if (pin.length() < 4) {
                    first.setErrorText(LocaleController.getString(R.string.HgPinTooShort));
                    fail(first);
                    return;
                }
                if (!pin.equals(repeat)) {
                    second.setErrorText(LocaleController.getString(R.string.HgPinMismatch));
                    second.setText("");
                    fail(second);
                    return;
                }
                AndroidUtilities.hideKeyboard(second);
                dialog.dismiss();
                done.run(pin);
            });
        }
    }

    /** Create or edit a "Тост" snippet. {@code existing == null} creates a new one. */
    public static void editSnippet(BaseFragment fragment, Snippet existing, Runnable changed) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();
        SnippetDao dao = HundredGramDatabase.Companion.get(context).getSnippets();

        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(LocaleController.getString(existing == null ? R.string.HgSnippetNew : R.string.HgSnippetEdit));
        builder.setCustomViewOffset(0);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        EditTextBoldCursor trigger = createInput(context, resourcesProvider, LocaleController.getString(R.string.HgSnippetCommand), true);
        trigger.setText(existing != null ? existing.getTrigger() : "/");
        trigger.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        trigger.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        layout.addView(trigger, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 24, 20, 24, 0));

        EditTextBoldCursor template = createInput(context, resourcesProvider, LocaleController.getString(R.string.HgSnippetText), false);
        template.setText(existing != null ? existing.getTemplate() : "");
        template.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        template.setMaxLines(6);
        layout.addView(template, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 20, 24, 8));

        builder.setView(layout);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        if (existing != null) {
            builder.setNeutralButton(LocaleController.getString(R.string.Delete), (d, which) -> {
                dao.delete(existing.getTrigger());
                ToastEngine.INSTANCE.invalidate();
                changed.run();
            });
        }
        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);
        if (existing != null) {
            View delete = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (delete instanceof android.widget.TextView) {
                ((android.widget.TextView) delete).setTextColor(Theme.getColor(Theme.key_text_RedBold, resourcesProvider));
            }
        }
        trigger.requestFocus();
        trigger.setSelection(trigger.length());

        View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (button != null) {
            button.setOnClickListener(v -> {
                String t = trigger.getText() == null ? "" : trigger.getText().toString().trim();
                String body = template.getText() == null ? "" : template.getText().toString();
                if (t.isEmpty() || t.contains(" ")) {
                    trigger.setErrorText(LocaleController.getString(R.string.HgSnippetInvalid));
                    fail(trigger);
                    return;
                }
                if (body.trim().isEmpty()) {
                    fail(template);
                    return;
                }
                if (existing != null && !existing.getTrigger().equals(t)) {
                    dao.delete(existing.getTrigger());
                }
                dao.upsert(new Snippet(0L, t, body, false, existing != null ? existing.getUseCount() : 0, System.currentTimeMillis()));
                ToastEngine.INSTANCE.invalidate();
                AndroidUtilities.hideKeyboard(template);
                dialog.dismiss();
                changed.run();
            });
        }
    }
}
