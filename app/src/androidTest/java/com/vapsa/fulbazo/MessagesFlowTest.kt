package com.vapsa.fulbazo

import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Bandeja de Mensajes, chat de grupo y chat privado con un amigo. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MessagesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        grantAppPermissions()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun login() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")
    }

    private fun sendMessage(text: String) {
        composeRule.onNode(hasText("Escribe un mensaje") and hasSetTextAction()).performTextInput(text)
        composeRule.onNodeWithContentDescription("Enviar").performClick()
        // La burbuja propia (no el texto que sigue en el campo mientras se envía).
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasContentDescription("Tú: $text", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun inbox_opensTheGroupChat_whereMembersCanWrite() {
        login()
        composeRule.onNodeWithContentDescription("Ver mensajes").performClick()
        waitForText("Oye, ¿vienes mañana?")
        // Un grupo de carlitos10 en el que estoy, sin ser el dueño.
        waitForText("Fulbito del sábado")

        composeRule.onNode(hasText("Pichanga de los jueves") and hasClickAction()).performClick()
        waitForText("¿Jugamos el jueves a las 8?")
        waitForText("carlitos10, mari.gol")
        sendMessage("Yo llevo la pelota")

        // De vuelta en la bandeja, el grupo muestra mi último mensaje.
        composeRule.onNodeWithContentDescription("Volver").performClick()
        waitForText("Tú: Yo llevo la pelota")
    }

    @Test
    fun friends_messageButton_opensAPrivateChat() {
        login()
        composeRule.onNodeWithText("Amigos").performClick()
        waitForText("mari.gol")

        composeRule.onNode(
            hasContentDescription("Enviar mensaje") and hasClickAction() and hasAnySibling(hasText("mari.gol", substring = true)),
        ).performClick()
        waitForText("Todavía no hay mensajes")
        sendMessage("¿Juegas el sábado?")
    }

    @Test
    fun groupCard_chatButton_opensTheGroupChat() {
        login()
        composeRule.onNodeWithText("Amigos").performClick()
        composeRule.onNode(hasText("Grupos", substring = true) and hasClickAction()).performClick()
        waitForText("Pichanga de los jueves")

        composeRule.onNodeWithContentDescription("Abrir chat del grupo").performClick()
        waitForText("¿Jugamos el jueves a las 8?")
    }
}
