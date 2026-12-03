package com.vapsa.fulbazo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import com.vapsa.fulbazo.ui.navigation.LaunchTarget
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Chat del partido: se abre desde el detalle, muestra los mensajes y permite escribir. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MatchChatFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var matchRepository: MatchRepository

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

    private fun openSeedMatch() {
        composeRule.activity.runOnUiThread {
            composeRule.activity.startActivity(
                LaunchTarget.intent(composeRule.activity, LaunchTarget.MatchDetail(FakeMatchRepository.SEED_MATCH_ID)),
            )
        }
    }

    private fun login() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")
    }

    @Test
    fun player_readsAndWritesInTheMatchChat() {
        runBlocking { matchRepository.joinMatch(FakeMatchRepository.SEED_MATCH_ID, "demo") }
        login()
        openSeedMatch()
        waitForText("Detalle del partido")

        // Dos mensajes de los compañeros todavía sin leer.
        composeRule.onNodeWithContentDescription("Chat del partido, 2 mensajes nuevos").performClick()
        waitForText("¿Quién lleva pelota?")
        waitForText("Yo llevo la mía")

        composeRule.onNode(hasText("Escribe un mensaje") and hasSetTextAction()).performTextInput("Llego 10 min tarde")
        composeRule.onNodeWithContentDescription("Enviar").performClick()
        waitForText("Llego 10 min tarde")
    }

    @Test
    fun notAPlayer_doesNotSeeTheChatButton() {
        login()
        openSeedMatch()
        waitForText("Detalle del partido")
        waitForText("Losa Deportiva Umacollo")

        check(composeRule.onAllNodesWithText("Chat del partido").fetchSemanticsNodes().isEmpty()) {
            "Quien no juega el partido no debe ver el chat"
        }
    }
}
