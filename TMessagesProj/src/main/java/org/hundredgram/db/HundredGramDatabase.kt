package org.hundredgram.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local-only 100gram storage (never synced to Telegram servers).
 * Plain SQLiteOpenHelper instead of Room: no annotation processor in the Telegram build,
 * and sensitive columns are AES-GCM encrypted with an Android Keystore key ([CryptoBox]).
 */
class HundredGramDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context, NAME, null, VERSION) {

    companion object {
        const val NAME = "hundredgram.db"
        const val VERSION = 3

        @Volatile
        private var instance: HundredGramDatabase? = null

        fun get(context: Context): HundredGramDatabase =
            instance ?: synchronized(this) {
                instance ?: HundredGramDatabase(context.applicationContext ?: context).also { instance = it }
            }

        val instanceOrNull: HundredGramDatabase? get() = instance

        val SCHEMA_V1 = listOf(
            """CREATE TABLE IF NOT EXISTS deleted_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account INTEGER NOT NULL,
                dialog_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                sender_id INTEGER NOT NULL DEFAULT 0,
                date INTEGER NOT NULL DEFAULT 0,
                deleted_at INTEGER NOT NULL,
                text BLOB,
                media_type TEXT,
                UNIQUE(account, dialog_id, message_id) ON CONFLICT REPLACE)""",
            "CREATE INDEX IF NOT EXISTS idx_deleted_dialog ON deleted_messages(account, dialog_id)",
            """CREATE TABLE IF NOT EXISTS message_edits (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account INTEGER NOT NULL,
                dialog_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                edit_date INTEGER NOT NULL,
                old_text BLOB,
                new_text BLOB)""",
            "CREATE INDEX IF NOT EXISTS idx_edits_msg ON message_edits(account, dialog_id, message_id)",
            """CREATE TABLE IF NOT EXISTS sober_rules (
                dialog_id INTEGER PRIMARY KEY,
                start_minute INTEGER NOT NULL,
                end_minute INTEGER NOT NULL,
                days_mask INTEGER NOT NULL DEFAULT 127,
                enabled INTEGER NOT NULL DEFAULT 1)""",
            """CREATE TABLE IF NOT EXISTS icebox (
                account INTEGER NOT NULL,
                dialog_id INTEGER NOT NULL,
                frozen_at INTEGER NOT NULL,
                unfreeze_at INTEGER NOT NULL,
                note TEXT,
                PRIMARY KEY(account, dialog_id))""",
            """CREATE TABLE IF NOT EXISTS toast_snippets (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                shortcut TEXT NOT NULL UNIQUE,
                template TEXT NOT NULL,
                is_markdown INTEGER NOT NULL DEFAULT 0,
                use_count INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL)""",
            """CREATE TABLE IF NOT EXISTS account_proxy (
                account INTEGER PRIMARY KEY,
                type TEXT NOT NULL,
                host TEXT NOT NULL,
                port INTEGER NOT NULL,
                username TEXT,
                password BLOB,
                secret BLOB)""",
            """CREATE TABLE IF NOT EXISTS duress_hidden (
                account INTEGER NOT NULL,
                dialog_id INTEGER NOT NULL,
                PRIMARY KEY(account, dialog_id))""",
        )
    }

    val deletedMessages by lazy { DeletedMessageDao(this) }
    val messageEdits by lazy { MessageEditDao(this) }
    val soberRules by lazy { SoberRuleDao(this) }
    val icebox by lazy { IceboxDao(this) }
    val snippets by lazy { SnippetDao(this) }
    val accountProxies by lazy { AccountProxyDao(this) }
    val duressHidden by lazy { DuressHiddenDao(this) }

    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        SCHEMA_V1.forEach { db.execSQL(it) }
        migrateTo2(db)
        migrateTo3(db)
        SnippetDao.seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        SCHEMA_V1.forEach { db.execSQL(it) }
        if (oldVersion < 2) migrateTo2(db)
        if (oldVersion < 3) migrateTo3(db)
    }

    /** v3: path of the saved copy of a deleted message's photo / file (app-private storage). */
    private fun migrateTo3(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE deleted_messages ADD COLUMN media_path TEXT")
    }

    /**
     * v2: Anti-Recall keys. Message ids are per account for private chats and basic groups and
     * per channel for channels/supergroups; peer_key is 0 or -channelId, the way updates name them.
     */
    private fun migrateTo2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE deleted_messages ADD COLUMN peer_key INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_peer ON deleted_messages(account, peer_key, message_id)")
    }
}
