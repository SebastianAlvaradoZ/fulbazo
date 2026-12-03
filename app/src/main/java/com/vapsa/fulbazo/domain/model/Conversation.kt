package com.vapsa.fulbazo.domain.model

/**
 * Conversación fuera de un partido: el chat de un grupo de amigos o un chat privado
 * entre dos amigos. [key] la identifica en las rutas y en las marcas de lectura.
 */
sealed interface Conversation {
    val key: String

    /** Chat de un grupo: lo ven el dueño y los integrantes. */
    data class Group(val groupId: String) : Conversation {
        override val key: String get() = GROUP_PREFIX + groupId
    }

    /**
     * Chat privado entre dos amigos. [chatId] junta los dos ids en orden alfabético
     * ("ana_luis"), así los dos abren el mismo chat.
     */
    data class Direct(val chatId: String) : Conversation {
        override val key: String get() = DIRECT_PREFIX + chatId

        val memberIds: List<String> get() = chatId.split(SEPARATOR)

        /** El otro integrante del chat, visto desde [myId]. */
        fun otherThan(myId: String): String? = memberIds.firstOrNull { it != myId }
    }

    companion object {
        private const val GROUP_PREFIX = "grupo_"
        private const val DIRECT_PREFIX = "chat_"
        private const val SEPARATOR = "_"

        fun direct(userA: String, userB: String): Direct =
            Direct(listOf(userA, userB).sorted().joinToString(SEPARATOR))

        /** Lo contrario de [key]; `null` si no es una conversación válida. */
        fun fromKey(key: String): Conversation? = when {
            key.startsWith(GROUP_PREFIX) -> key.removePrefix(GROUP_PREFIX).takeIf { it.isNotBlank() }?.let(::Group)
            key.startsWith(DIRECT_PREFIX) -> key.removePrefix(DIRECT_PREFIX)
                .takeIf { id -> id.split(SEPARATOR).let { it.size == 2 && it.all(String::isNotBlank) && it[0] != it[1] } }
                ?.let(::Direct)
            else -> null
        }
    }
}
