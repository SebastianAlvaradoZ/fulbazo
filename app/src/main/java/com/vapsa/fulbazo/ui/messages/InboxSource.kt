package com.vapsa.fulbazo.ui.messages

import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.domain.model.FriendGroup
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.ConversationRepository
import com.vapsa.fulbazo.domain.repository.FriendRepository
import com.vapsa.fulbazo.domain.repository.GroupRepository
import com.vapsa.fulbazo.domain.repository.PlayerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Inject

/** Una fila de la bandeja de Mensajes: un grupo o un amigo. */
data class InboxItem(
    val conversation: Conversation,
    val title: String,
    /** Foto y nombre para el avatar; los grupos muestran un ícono. */
    val photoUri: String? = null,
    val avatarName: String? = null,
    val lastMessage: String? = null,
    val lastAuthor: String? = null,
    val lastIsMine: Boolean = false,
    val lastSentAt: LocalDateTime? = null,
    val unreadCount: Int = 0,
) {
    val isGroup: Boolean get() = conversation is Conversation.Group
}

/**
 * Junta los chats del usuario: sus grupos (como dueño o integrante) y un chat privado
 * con cada amigo. Cuenta los mensajes de otros que llegaron después de la última vez
 * que abrió cada chat.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxSource @Inject constructor(
    private val authRepository: AuthRepository,
    private val groupRepository: GroupRepository,
    private val friendRepository: FriendRepository,
    private val playerRepository: PlayerRepository,
    private val conversationRepository: ConversationRepository,
    private val readRepository: ChatReadRepository,
) {

    fun observe(): Flow<List<InboxItem>> = authRepository.currentUser
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { userId -> if (userId == null) flowOf(emptyList()) else observeFor(userId) }

    private fun observeFor(userId: String): Flow<List<InboxItem>> =
        combine(
            groupRepository.observeGroupsWithMember(userId),
            friendRepository.observeFriendIds(userId),
        ) { groups, friends -> groups to friends }
            .distinctUntilChanged()
            .flatMapLatest { (groups, friends) ->
                val conversations = groups.map { Conversation.Group(it.id) } +
                    friends.sorted().map { Conversation.direct(userId, it) }
                combine(activityOf(conversations, userId), playerRepository.observePlayers()) { activity, players ->
                    buildInbox(userId, groups, friends, activity, players)
                }
            }

    private fun activityOf(conversations: List<Conversation>, userId: String): Flow<Map<String, ChatActivity>> {
        if (conversations.isEmpty()) return flowOf(emptyMap())
        val flows = conversations.map { conversation ->
            combine(
                // Un chat que no se puede leer (por ejemplo, ya no son amigos) queda vacío.
                conversationRepository.observeMessages(conversation).catch { emit(emptyList()) },
                readRepository.observeLastRead(conversation.key),
            ) { messages, lastRead -> conversation.key to ChatActivity.of(messages, lastRead, userId) }
        }
        return combine(flows) { it.toMap() }
    }
}

/** Último mensaje y no leídos de un chat. */
internal data class ChatActivity(val last: ChatMessage?, val unread: Int) {
    companion object {
        fun of(messages: List<ChatMessage>, lastRead: LocalDateTime?, userId: String) = ChatActivity(
            last = messages.maxByOrNull { it.sentAt },
            unread = messages.count { it.authorId != userId && (lastRead == null || it.sentAt.isAfter(lastRead)) },
        )
    }
}

/**
 * Arriba los chats con mensajes, del más reciente al más antiguo; después los grupos y
 * los amigos con los que aún no se ha escrito, por nombre.
 */
internal fun buildInbox(
    userId: String,
    groups: List<FriendGroup>,
    friendIds: Set<String>,
    activity: Map<String, ChatActivity>,
    players: Map<String, PlayerSummary>,
): List<InboxItem> {
    fun InboxItem.withActivity(): InboxItem {
        val chat = activity[conversation.key] ?: return this
        val last = chat.last ?: return copy(unreadCount = chat.unread)
        return copy(
            lastMessage = last.text,
            lastAuthor = players[last.authorId]?.nickname,
            lastIsMine = last.authorId == userId,
            lastSentAt = last.sentAt,
            unreadCount = chat.unread,
        )
    }
    val groupItems = groups.map { InboxItem(Conversation.Group(it.id), it.name).withActivity() }
    val friendItems = friendIds.mapNotNull { id ->
        val friend = players[id]?.takeUnless { it.isDeleted } ?: return@mapNotNull null
        InboxItem(
            conversation = Conversation.direct(userId, id),
            title = friend.nickname,
            photoUri = friend.photoUri,
            avatarName = friend.fullName.ifBlank { friend.nickname },
        ).withActivity()
    }
    val (active, quiet) = (groupItems + friendItems).partition { it.lastSentAt != null }
    return active.sortedByDescending { it.lastSentAt } +
        quiet.sortedWith(compareBy<InboxItem> { !it.isGroup }.thenBy { it.title.lowercase() })
}
