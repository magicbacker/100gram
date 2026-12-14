package org.hundredgram.db

data class DeletedMessage(
    val id: Long = 0,
    val account: Int,
    val dialogId: Long,
    val messageId: Int,
    val senderId: Long,
    val date: Int,
    val deletedAt: Long,
    val text: String?,
    val mediaType: String?,
    /** 0 for private chats / basic groups, -channelId for channels (see HundredGramDatabase v2). */
    val peerKey: Long = 0,
    /** Saved copy of the photo / file, if any (it may still be downloading or have failed). */
    val mediaPath: String? = null,
)

data class MessageEdit(
    val id: Long = 0,
    val account: Int,
    val dialogId: Long,
    val messageId: Int,
    val editDate: Int,
    val oldText: String?,
    val newText: String?,
)

data class SoberRule(
    val dialogId: Long,
    val startMinute: Int,
    val endMinute: Int,
    /** bit 0 = Monday ... bit 6 = Sunday */
    val daysMask: Int = 0x7F,
    val enabled: Boolean = true,
)

data class IceboxEntry(
    val account: Int,
    val dialogId: Long,
    val frozenAt: Long,
    val unfreezeAt: Long,
    val note: String?,
)

data class Snippet(
    val id: Long = 0,
    val trigger: String,
    val template: String,
    val isMarkdown: Boolean = false,
    val useCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class AccountProxy(
    val account: Int,
    val type: String,
    val host: String,
    val port: Int,
    val username: String?,
    val password: String?,
    val secret: String?,
)
