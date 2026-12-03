package com.vapsa.fulbazo.ui.navigation

/**
 * Rutas de navegación de la aplicación.
 */
object AppRoutes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val MAP = "map"
    const val MATCH = "match"
    const val FRIENDS = "friends"
    const val PROFILE = "profile"
    const val MY_STATS = "my_stats"
    const val EDIT_PROFILE = "edit_profile"
    const val COURT_ID_ARG = "courtId"
    const val CREATE_MATCH = "create_match?$COURT_ID_ARG={$COURT_ID_ARG}"

    /** Con [courtId], el formulario abre con esa losa ya elegida. */
    fun createMatch(courtId: String? = null): String =
        if (courtId == null) "create_match" else "create_match?$COURT_ID_ARG=$courtId"
    const val INVITATIONS = "invitations"

    const val MATCH_ID_ARG = "matchId"
    const val MATCH_DETAIL = "match_detail/{$MATCH_ID_ARG}"

    fun matchDetail(matchId: String): String = "match_detail/$matchId"

    const val MATCH_CHAT = "match_chat/{$MATCH_ID_ARG}"

    fun matchChat(matchId: String): String = "match_chat/$matchId"

    const val RATE = "rate/{$MATCH_ID_ARG}"

    fun rate(matchId: String): String = "rate/$matchId"

    const val PLAYER_ID_ARG = "playerId"
    const val PLAYER = "player/{$PLAYER_ID_ARG}"

    fun player(playerId: String): String = "player/$playerId"

    const val MESSAGES = "messages"

    const val CONVERSATION_KEY_ARG = "conversationKey"
    const val CONVERSATION = "conversation/{$CONVERSATION_KEY_ARG}"

    /** [key] es la [com.vapsa.fulbazo.domain.model.Conversation.key] del grupo o del chat privado. */
    fun conversation(key: String): String = "conversation/$key"

    const val GROUP_ID_ARG = "groupId"
    const val GROUP_EDITOR = "group_editor?$GROUP_ID_ARG={$GROUP_ID_ARG}"

    /** Sin [groupId] abre el editor para crear un grupo nuevo. */
    fun groupEditor(groupId: String? = null): String =
        if (groupId == null) "group_editor" else "group_editor?$GROUP_ID_ARG=$groupId"
}
