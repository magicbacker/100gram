package org.hundredgram.db

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

private fun Cursor.long(col: String) = getLong(getColumnIndexOrThrow(col))
private fun Cursor.int(col: String) = getInt(getColumnIndexOrThrow(col))
private fun Cursor.str(col: String): String? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getString(it) }
private fun Cursor.blob(col: String): ByteArray? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getBlob(it) }

private inline fun <T> Cursor.mapAll(mapper: (Cursor) -> T): List<T> = use { c ->
    val out = ArrayList<T>(c.count)
    while (c.moveToNext()) out.add(mapper(c))
    out
}

/** Anti-Recall: messages deleted by the other side, stored locally and encrypted. */
class DeletedMessageDao(private val db: HundredGramDatabase) {
    fun insert(m: DeletedMessage): Long = db.writableDatabase.insert("deleted_messages", null, ContentValues().apply {
        put("account", m.account)
        put("dialog_id", m.dialogId)
        put("message_id", m.messageId)
        put("sender_id", m.senderId)
        put("date", m.date)
        put("deleted_at", m.deletedAt)
        put("text", CryptoBox.encrypt(m.text))
        put("media_type", m.mediaType)
        put("peer_key", m.peerKey)
        put("media_path", m.mediaPath)
    })

    /** (account, peerKey, messageId) of every recalled message, for the in-memory index. */
    fun allKeys(): List<Triple<Int, Long, Int>> =
        db.readableDatabase.rawQuery("SELECT account, peer_key, message_id FROM deleted_messages", null)
            .mapAll { Triple(it.getInt(0), it.getLong(1), it.getInt(2)) }

    fun isDeleted(account: Int, dialogId: Long, messageId: Int): Boolean =
        db.readableDatabase.rawQuery(
            "SELECT 1 FROM deleted_messages WHERE account=? AND dialog_id=? AND message_id=? LIMIT 1",
            arrayOf(account.toString(), dialogId.toString(), messageId.toString())
        ).use { it.moveToFirst() }

    fun forDialog(account: Int, dialogId: Long, limit: Int = 200): List<DeletedMessage> =
        db.readableDatabase.rawQuery(
            "SELECT * FROM deleted_messages WHERE account=? AND dialog_id=? ORDER BY message_id DESC LIMIT ?",
            arrayOf(account.toString(), dialogId.toString(), limit.toString())
        ).mapAll(::map)

    /** Deletes rows older than [timestampMs] and returns them (for their keys and media files). */
    fun purgeOlderThan(timestampMs: Long): List<DeletedMessage> {
        val args = arrayOf(timestampMs.toString())
        val rows = db.readableDatabase.rawQuery("SELECT * FROM deleted_messages WHERE deleted_at < ?", args).mapAll(::map)
        if (rows.isNotEmpty()) db.writableDatabase.delete("deleted_messages", "deleted_at < ?", args)
        return rows
    }

    /** Every saved media path, to remove the files when the journal is cleared. */
    fun allMediaPaths(): List<String> =
        db.readableDatabase.rawQuery("SELECT media_path FROM deleted_messages WHERE media_path IS NOT NULL", null)
            .mapAll { it.getString(0) }

    /** Newest deletions first, for the journal. */
    fun recent(limit: Int = 300): List<DeletedMessage> =
        db.readableDatabase.rawQuery(
            "SELECT * FROM deleted_messages ORDER BY deleted_at DESC, id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).mapAll(::map)

    fun clear(): Int = db.writableDatabase.delete("deleted_messages", null, null)

    private fun map(c: Cursor) = DeletedMessage(
        id = c.long("id"), account = c.int("account"), dialogId = c.long("dialog_id"),
        messageId = c.int("message_id"), senderId = c.long("sender_id"), date = c.int("date"),
        deletedAt = c.long("deleted_at"), text = CryptoBox.decrypt(c.blob("text")), mediaType = c.str("media_type"),
        peerKey = c.long("peer_key"), mediaPath = c.str("media_path"),
    )
}

/** Edit history for the "edited" badge / history sheet. */
class MessageEditDao(private val db: HundredGramDatabase) {
    fun insert(e: MessageEdit): Long = db.writableDatabase.insert("message_edits", null, ContentValues().apply {
        put("account", e.account)
        put("dialog_id", e.dialogId)
        put("message_id", e.messageId)
        put("edit_date", e.editDate)
        put("old_text", CryptoBox.encrypt(e.oldText))
        put("new_text", CryptoBox.encrypt(e.newText))
    })

    fun history(account: Int, dialogId: Long, messageId: Int): List<MessageEdit> =
        db.readableDatabase.rawQuery(
            "SELECT * FROM message_edits WHERE account=? AND dialog_id=? AND message_id=? ORDER BY edit_date ASC",
            arrayOf(account.toString(), dialogId.toString(), messageId.toString())
        ).mapAll {
            MessageEdit(
                id = it.long("id"), account = it.int("account"), dialogId = it.long("dialog_id"),
                messageId = it.int("message_id"), editDate = it.int("edit_date"),
                oldText = CryptoBox.decrypt(it.blob("old_text")), newText = CryptoBox.decrypt(it.blob("new_text")),
            )
        }

    /** (account, dialogId, messageId) of every message with saved edits. */
    fun allKeys(): List<Triple<Int, Long, Int>> =
        db.readableDatabase.rawQuery("SELECT DISTINCT account, dialog_id, message_id FROM message_edits", null)
            .mapAll { Triple(it.getInt(0), it.getLong(1), it.getInt(2)) }

    fun editCount(account: Int, dialogId: Long, messageId: Int): Int =
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM message_edits WHERE account=? AND dialog_id=? AND message_id=?",
            arrayOf(account.toString(), dialogId.toString(), messageId.toString())
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
}

/** Per-chat Sober Lock schedules (global schedule lives in HundredGramConfig). */
class SoberRuleDao(private val db: HundredGramDatabase) {
    fun upsert(r: SoberRule) {
        db.writableDatabase.insertWithOnConflict("sober_rules", null, ContentValues().apply {
            put("dialog_id", r.dialogId)
            put("start_minute", r.startMinute)
            put("end_minute", r.endMinute)
            put("days_mask", r.daysMask)
            put("enabled", if (r.enabled) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun get(dialogId: Long): SoberRule? =
        db.readableDatabase.rawQuery("SELECT * FROM sober_rules WHERE dialog_id=?", arrayOf(dialogId.toString()))
            .mapAll(::map).firstOrNull()

    fun all(): List<SoberRule> = db.readableDatabase.rawQuery("SELECT * FROM sober_rules", null).mapAll(::map)

    fun delete(dialogId: Long) = db.writableDatabase.delete("sober_rules", "dialog_id=?", arrayOf(dialogId.toString()))

    private fun map(c: Cursor) = SoberRule(
        dialogId = c.long("dialog_id"), startMinute = c.int("start_minute"), endMinute = c.int("end_minute"),
        daysMask = c.int("days_mask"), enabled = c.int("enabled") == 1,
    )
}

/** Icebox: locally hidden chats with an automatic return time. */
class IceboxDao(private val db: HundredGramDatabase) {
    fun freeze(e: IceboxEntry) {
        db.writableDatabase.insertWithOnConflict("icebox", null, ContentValues().apply {
            put("account", e.account)
            put("dialog_id", e.dialogId)
            put("frozen_at", e.frozenAt)
            put("unfreeze_at", e.unfreezeAt)
            put("note", e.note)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun unfreeze(account: Int, dialogId: Long) =
        db.writableDatabase.delete("icebox", "account=? AND dialog_id=?", arrayOf(account.toString(), dialogId.toString()))

    fun all(): List<IceboxEntry> = db.readableDatabase.rawQuery("SELECT * FROM icebox ORDER BY unfreeze_at", null).mapAll {
        IceboxEntry(it.int("account"), it.long("dialog_id"), it.long("frozen_at"), it.long("unfreeze_at"), it.str("note"))
    }

    fun deleteExpired(now: Long): Int = db.writableDatabase.delete("icebox", "unfreeze_at <= ?", arrayOf(now.toString()))
}

/** "Тост" snippets. */
class SnippetDao(private val db: HundredGramDatabase) {
    companion object {
        fun seed(db: SQLiteDatabase) {
            val now = System.currentTimeMillis()
            listOf(
                "/ш" to "Шот за здоровье! 🥃",
                "/тост" to "За тех, кто в чате! 🥂",
                "/адрес" to "Скинь, пожалуйста, точный адрес и время.",
                "/ок" to "Принято, сделаю ✅",
            ).forEach { (t, v) ->
                db.insertWithOnConflict("toast_snippets", null, ContentValues().apply {
                    put("shortcut", t); put("template", v); put("is_markdown", 0); put("use_count", 0); put("updated_at", now)
                }, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
    }

    fun all(): List<Snippet> = db.readableDatabase.rawQuery("SELECT * FROM toast_snippets ORDER BY shortcut", null).mapAll {
        Snippet(it.long("id"), it.str("shortcut") ?: "", it.str("template") ?: "", it.int("is_markdown") == 1, it.int("use_count"), it.long("updated_at"))
    }

    fun upsert(s: Snippet) {
        db.writableDatabase.insertWithOnConflict("toast_snippets", null, ContentValues().apply {
            if (s.id != 0L) put("id", s.id)
            put("shortcut", s.trigger)
            put("template", s.template)
            put("is_markdown", if (s.isMarkdown) 1 else 0)
            put("use_count", s.useCount)
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun delete(trigger: String) = db.writableDatabase.delete("toast_snippets", "shortcut=?", arrayOf(trigger))

    fun bumpUse(trigger: String) =
        db.writableDatabase.execSQL("UPDATE toast_snippets SET use_count = use_count + 1 WHERE shortcut=?", arrayOf(trigger))
}

/** Per-account proxy binding (Nekogram proxy manager extension). */
class AccountProxyDao(private val db: HundredGramDatabase) {
    fun bind(p: AccountProxy) {
        db.writableDatabase.insertWithOnConflict("account_proxy", null, ContentValues().apply {
            put("account", p.account)
            put("type", p.type)
            put("host", p.host)
            put("port", p.port)
            put("username", p.username)
            put("password", CryptoBox.encrypt(p.password))
            put("secret", CryptoBox.encrypt(p.secret))
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun get(account: Int): AccountProxy? =
        db.readableDatabase.rawQuery("SELECT * FROM account_proxy WHERE account=?", arrayOf(account.toString())).mapAll {
            AccountProxy(
                it.int("account"), it.str("type") ?: "socks5", it.str("host") ?: "", it.int("port"),
                it.str("username"), CryptoBox.decrypt(it.blob("password")), CryptoBox.decrypt(it.blob("secret")),
            )
        }.firstOrNull()

    fun unbind(account: Int) = db.writableDatabase.delete("account_proxy", "account=?", arrayOf(account.toString()))
}

/** Chats hidden while the duress PIN session is active. */
class DuressHiddenDao(private val db: HundredGramDatabase) {
    fun all(): List<Pair<Int, Long>> =
        db.readableDatabase.rawQuery("SELECT account, dialog_id FROM duress_hidden", null).mapAll { it.int("account") to it.long("dialog_id") }

    fun add(account: Int, dialogId: Long) {
        db.writableDatabase.insertWithOnConflict("duress_hidden", null, ContentValues().apply {
            put("account", account); put("dialog_id", dialogId)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun remove(account: Int, dialogId: Long) =
        db.writableDatabase.delete("duress_hidden", "account=? AND dialog_id=?", arrayOf(account.toString(), dialogId.toString()))
}
