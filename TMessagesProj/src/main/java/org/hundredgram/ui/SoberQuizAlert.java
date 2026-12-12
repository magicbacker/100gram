package org.hundredgram.ui;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hundredgram.features.soberlock.SoberLock;
import org.hundredgram.features.soberlock.SoberQuiz;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.List;

/** «Трезвый режим» alerts, styled as native Telegram dialogs. */
public final class SoberQuizAlert {

    private SoberQuizAlert() {
    }

    /** Called when a message/call was blocked. Returns false when there is no screen to show it on. */
    public static boolean showBlocked(CharSequence reason) {
        BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (fragment == null || fragment.getParentActivity() == null) {
            return false;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.HgSober));
        builder.setMessage(reason + "\n\n" + LocaleController.getString(R.string.HgSoberEarlyHint));
        builder.setPositiveButton(LocaleController.getString(R.string.HgSoberTakeTest), (dialog, which) -> showQuiz(fragment, null));
        builder.setNegativeButton(LocaleController.getString(R.string.HgSoberNotNow), null);
        fragment.showDialog(builder.create());
        return true;
    }

    /** Three tasks; all must be solved to unlock for {@link SoberLock#EARLY_UNLOCK_MS}. */
    public static void showQuiz(BaseFragment fragment, Runnable onUnlocked) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();
        SoberQuiz quiz = new SoberQuiz();

        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.HgSoberQuiz));
        builder.setCustomViewOffset(0);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        List<EditTextBoldCursor> inputs = new ArrayList<>();
        List<SoberQuiz.Task> tasks = quiz.getTasks();
        for (int i = 0; i < tasks.size(); i++) {
            TextView question = new TextView(context);
            question.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            question.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
            question.setText((i + 1) + ". " + tasks.get(i).getQuestion());
            layout.addView(question, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, i == 0 ? 12 : 18, 24, 0));

            EditTextBoldCursor input = HgAlerts.createInput(context, resourcesProvider, "", true);
            if (i < 2) {
                input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
            } else {
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            }
            layout.addView(input, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 24, 6, 24, 0));
            inputs.add(input);
        }
        layout.setPadding(0, 0, 0, AndroidUtilities.dp(8));

        builder.setView(layout);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setPositiveButton(LocaleController.getString(R.string.HgSoberCheck), null);
        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);
        if (!inputs.isEmpty()) {
            inputs.get(0).requestFocus();
            AndroidUtilities.showKeyboard(inputs.get(0));
        }

        View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (button != null) {
            button.setOnClickListener(v -> {
                List<String> answers = new ArrayList<>();
                for (EditTextBoldCursor input : inputs) {
                    answers.add(input.getText() == null ? "" : input.getText().toString());
                }
                AndroidUtilities.hideKeyboard(v);
                dialog.dismiss();
                if (quiz.check(answers)) {
                    SoberLock.INSTANCE.unlockEarly(SoberLock.EARLY_UNLOCK_MS);
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.HgSoberUnlocked)).show();
                    if (onUnlocked != null) {
                        onUnlocked.run();
                    }
                } else {
                    BotWebViewVibrationEffect.APP_ERROR.vibrate();
                    BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.HgSoberWrong)).show();
                }
            });
        }
    }
}
