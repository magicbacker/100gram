package org.hundredgram.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.hundredgram.HundredGram
import org.hundredgram.HundredGramConfig
import org.hundredgram.db.HundredGramDatabase
import org.hundredgram.db.Snippet
import org.hundredgram.features.applock.AppLock
import org.hundredgram.features.icebox.Icebox
import org.hundredgram.features.quickshot.QuickShot
import org.hundredgram.features.soberlock.SoberLock
import org.hundredgram.features.soberlock.SoberQuizDialog
import org.hundredgram.features.toast.ToastEngine
import java.text.DateFormat
import java.util.Date
import kotlin.reflect.KMutableProperty0

/** «100gram Preferences». Plain framework views: no dependency on Telegram UI internals. */
class HundredGramSettingsActivity : Activity() {

    private val night by lazy {
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    private val bg get() = if (night) Color.BLACK else Color.parseColor("#F3F8FC")
    private val card get() = if (night) Color.parseColor("#0E1216") else Color.WHITE
    private val fg get() = if (night) Color.parseColor("#E8F1F8") else Color.parseColor("#0B1014")
    private val muted get() = if (night) Color.parseColor("#8DA2B5") else Color.parseColor("#5B6D7D")
    private val accent get() = if (night) Color.parseColor("#BFE3FF") else Color.parseColor("#2C7BB8")

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (night) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        super.onCreate(savedInstanceState)
        HundredGram.init(this)
        window.statusBarColor = bg
        render()
    }

    private fun render() {
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }
        header()

        section("👻 Приватность и Ghost Mode")
        toggle("Ghost Mode", "Мастер-переключатель", HundredGramConfig::ghostMode)
        toggle("Скрывать «в сети»", null, HundredGramConfig::ghostHideOnline)
        toggle("Скрывать «печатает…»", null, HundredGramConfig::ghostHideTyping)
        toggle("Не отправлять прочтение", null, HundredGramConfig::ghostHideRead)
        toggle("Невидимый просмотр историй", null, HundredGramConfig::ghostHideStoryViews)
        toggle("Отправлять прочтение при ответе", null, HundredGramConfig::ghostReadOnReply)
        action("Белый список чатов", "${HundredGramConfig.ghostWhitelist.size} чат(ов) · или «..ghost» в чате") {
            editIds("Белый список Ghost Mode", HundredGramConfig::ghostWhitelist)
        }
        toggle("Anti-Recall", "Сохранять удалённые сообщения локально", HundredGramConfig::antiRecall)
        toggle("История правок", "Хранить предыдущие версии сообщений", HundredGramConfig::keepEditHistory)

        section("🛡 Защита устройства")
        toggle("Блокировка приложения", if (HundredGramConfig.pinHash == null) "Сначала задайте PIN" else "PIN / биометрия", HundredGramConfig::appLockEnabled) {
            if (it && HundredGramConfig.pinHash == null) {
                HundredGramConfig.appLockEnabled = false
                askPin("Новый PIN") { pin -> AppLock.setPin(pin); HundredGramConfig.appLockEnabled = true; render() }
            }
        }
        action("Сменить PIN", null) { askPin("Новый PIN") { AppLock.setPin(it); toast("PIN сохранён") } }
        action("Ложный PIN (Duress)", if (HundredGramConfig.duressHash != null) "Задан" else "Не задан") {
            askPin("Ложный PIN (пусто = удалить)", allowEmpty = true) { AppLock.setDuressPin(it); render() }
        }
        toggle("Биометрия", null, HundredGramConfig::appLockBiometric)
        toggle("Streamer Mode", "FLAG_SECURE, скрытие превью в «Недавних»", HundredGramConfig::streamerMode) { recreate() }
        toggle("Запрет скриншотов", null, HundredGramConfig::secureScreen) { recreate() }
        hint("Чат, скрываемый при ложном PIN: напишите в нём «..secret».")

        section("🥃 Трезвый режим")
        toggle("Включить вручную", null, HundredGramConfig::soberManual)
        toggle("По расписанию", "${fmt(HundredGramConfig.soberStartMinute)} – ${fmt(HundredGramConfig.soberEndMinute)}", HundredGramConfig::soberScheduleEnabled)
        action("Начало", fmt(HundredGramConfig.soberStartMinute)) { pickTime(HundredGramConfig.soberStartMinute) { HundredGramConfig.soberStartMinute = it; render() } }
        action("Конец", fmt(HundredGramConfig.soberEndMinute)) { pickTime(HundredGramConfig.soberEndMinute) { HundredGramConfig.soberEndMinute = it; render() } }
        toggle("Блокировать звонки", null, HundredGramConfig::soberBlockCalls)
        action("Чаты под замком", if (HundredGramConfig.soberDialogs.isEmpty()) "Все чаты · или «..sober» в чате" else "${HundredGramConfig.soberDialogs.size} чат(ов)") {
            editIds("Чаты Трезвого режима (пусто = все)", HundredGramConfig::soberDialogs)
        }
        action("Досрочная разблокировка", "3 задачи → 30 минут свободы") { SoberQuizDialog.showQuiz(this) { render() } }
        if (SoberLock.isActiveFor(0) || HundredGramConfig.soberManual) hint("Сейчас режим активен")

        section("⚡ Шот (Quick Shot)")
        action("Таймер по умолчанию", "${QuickShot.defaultTtl()} с") {
            val opts = QuickShot.OPTIONS_SEC
            AlertDialog.Builder(this).setTitle("Таймер автоудаления")
                .setItems(opts.map { "$it секунд" }.toTypedArray()) { _, i -> HundredGramConfig.quickShotTtl = opts[i]; render() }
                .show()
        }

        section("🥂 Тост (сниппеты)")
        toggle("Автозамена в поле ввода", null, HundredGramConfig::toastEnabled)
        val snippets = HundredGramDatabase.get(this).snippets.all()
        snippets.forEach { s -> action(s.trigger, s.template.take(60)) { editSnippet(s) } }
        action("＋ Добавить сниппет", "Например: /ш → «Шот за здоровье!»") { editSnippet(null) }

        section("❄️ Заморозка (Icebox)")
        toggle("Icebox", "Локально, без запросов к серверу", HundredGramConfig::iceboxEnabled)
        val entries = Icebox.entries()
        if (entries.isEmpty()) hint("Пусто. В любом чате напишите «..ice 2h» (s/m/h/d).")
        entries.forEach { e ->
            action("Чат ${e.dialogId}", "Вернётся: ${DateFormat.getDateTimeInstance().format(Date(e.unfreezeAt))} · нажмите, чтобы вернуть сейчас") {
                Icebox.unfreeze(e.account, e.dialogId); render()
            }
        }

        section("🎨 Внешний вид")
        IconSwitcher.variants.forEach { v ->
            action((if (HundredGramConfig.launcherIcon == v.id) "● " else "○ ") + v.title, null) {
                IconSwitcher.apply(this, v.id); toast("Иконка изменится через несколько секунд"); render()
            }
        }
        action("Темы Crystal Frost / Black Label", "Скачать .attheme со страницы релиза") { open("${HundredGram.REPO_URL}/releases/latest") }

        section("ℹ️ О приложении")
        action("100gram", "Автор: ${HundredGram.AUTHOR} · GPLv3 · основано на Nekogram") { open(HundredGram.REPO_URL) }

        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(list) })
    }

    // ---- building blocks -------------------------------------------------------------------

    private fun header() {
        list.addView(TextView(this).apply {
            text = "100gram"
            setTextColor(fg); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
        })
        list.addView(TextView(this).apply {
            text = "Preferences · by ${HundredGram.AUTHOR}"
            setTextColor(muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, dp(8))
        })
    }

    private fun section(title: String) {
        list.addView(TextView(this).apply {
            text = title
            setTextColor(accent); typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(4), dp(20), 0, dp(6))
        })
    }

    private fun hint(text: String) {
        list.addView(TextView(this).apply {
            this.text = text; setTextColor(muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        })
    }

    private fun row(title: String, subtitle: String?, trailing: View?, onClick: () -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(card)
            setPadding(dp(16), dp(12), dp(12), dp(12))
            isClickable = true
            setOnClickListener { onClick() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply { text = title; setTextColor(fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) })
        if (!subtitle.isNullOrEmpty()) {
            texts.addView(TextView(this).apply { text = subtitle; setTextColor(muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f) })
        }
        r.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) r.addView(trailing)
        list.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(1) })
    }

    private fun toggle(title: String, subtitle: String?, prop: KMutableProperty0<Boolean>, after: ((Boolean) -> Unit)? = null) {
        val sw = Switch(this).apply { isChecked = prop.get(); isClickable = false }
        row(title, subtitle, sw) {
            val v = !prop.get()
            prop.set(v); sw.isChecked = v
            after?.invoke(v)
        }
    }

    private fun action(title: String, subtitle: String?, onClick: () -> Unit) = row(title, subtitle, null, onClick)

    // ---- dialogs ---------------------------------------------------------------------------

    private fun askPin(title: String, allowEmpty: Boolean = false, done: (String) -> Unit) {
        val et = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        AlertDialog.Builder(this).setTitle(title).setView(wrap(et))
            .setPositiveButton("OK") { _, _ ->
                val pin = et.text.toString()
                when {
                    pin.isEmpty() && allowEmpty -> done(pin)
                    pin.length < 4 -> toast("Минимум 4 цифры")
                    pin == "" -> Unit
                    else -> done(pin)
                }
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun editIds(title: String, prop: KMutableProperty0<Set<Long>>) {
        val et = EditText(this).apply {
            setText(prop.get().joinToString(", "))
            hint = "ID чатов через запятую"
        }
        AlertDialog.Builder(this).setTitle(title).setView(wrap(et))
            .setPositiveButton("Сохранить") { _, _ ->
                prop.set(et.text.split(',', ' ', '\n').mapNotNull { it.trim().toLongOrNull() }.toSet()); render()
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun editSnippet(existing: Snippet?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val trig = EditText(this).apply { hint = "Команда, например /ш"; setText(existing?.trigger ?: "/") }
        val tpl = EditText(this).apply { hint = "Шаблон ({date}, {time})"; setText(existing?.template ?: ""); minLines = 3 }
        box.addView(trig); box.addView(tpl)
        val dao = HundredGramDatabase.get(this).snippets
        val b = AlertDialog.Builder(this).setTitle(if (existing == null) "Новый сниппет" else "Сниппет").setView(wrap(box))
            .setPositiveButton("Сохранить") { _, _ ->
                val t = trig.text.toString().trim()
                if (t.isEmpty() || t.contains(' ') || tpl.text.isEmpty()) { toast("Команда без пробелов и непустой шаблон"); return@setPositiveButton }
                if (existing != null && existing.trigger != t) dao.delete(existing.trigger)
                dao.upsert(Snippet(trigger = t, template = tpl.text.toString(), useCount = existing?.useCount ?: 0))
                ToastEngine.invalidate(); render()
            }
            .setNegativeButton("Отмена", null)
        if (existing != null) b.setNeutralButton("Удалить") { _, _ -> dao.delete(existing.trigger); ToastEngine.invalidate(); render() }
        b.show()
    }

    private fun pickTime(minute: Int, done: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> done(h * 60 + m) }, minute / 60, minute % 60, true).show()
    }

    private fun wrap(v: View) = LinearLayout(this).apply {
        setPadding(dp(20), dp(8), dp(20), 0)
        addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun open(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Throwable) { toast(url) }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun fmt(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
