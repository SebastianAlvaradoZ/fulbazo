package com.vapsa.fulbazo

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import com.vapsa.fulbazo.domain.repository.MatchRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El anfitrión finaliza un partido que ya empezó y enseguida puede evaluar a los jugadores. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FinishMatchFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var matchRepository: MatchRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        grantAppPermissions()
    }

    private fun waitForText(text: String, timeoutMillis: Long = 10_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun host_finishesStartedMatch_andRatingOpens() {
        // Partido de demo que empezó hace media hora, con carlitos10 inscrito.
        runBlocking {
            val match = matchRepository.createMatch(
                "demo",
                NewMatch("losa-sachaca", LocalDateTime.now().minusMinutes(30), slots = 10, level = MatchLevel.ANY),
            ).getOrThrow()
            matchRepository.joinMatch(match.id, "carlos")
        }

        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")

        composeRule.onNodeWithText("Partidos").performClick()
        waitForText("Próximos (")
        val card = hasText("Losa Deportiva Sachaca") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(card)
        composeRule.onNode(card).performClick()
        waitForText("Detalle del partido")

        val finish = hasText("Finalizar partido") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(finish)
        composeRule.onNode(finish).performClick()
        composeRule.onNode(hasText("Finalizar") and hasClickAction()).performClick()

        waitForText("Partido finalizado")
        waitForText("Este partido ya se jugó")
        val rate = hasText("Evaluar jugadores") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(rate)
        composeRule.onNode(rate).performClick()
        waitForText("carlitos10")
    }

    @Test
    fun host_startsTheMatchBeforeTime_thenFinishesIt() {
        // Partido de demo que empieza en una hora, con carlitos10 inscrito.
        runBlocking {
            val match = matchRepository.createMatch(
                "demo",
                NewMatch("losa-zamacola", LocalDateTime.now().plusHours(1), slots = 10, level = MatchLevel.ANY),
            ).getOrThrow()
            matchRepository.joinMatch(match.id, "carlos")
        }

        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")

        composeRule.onNodeWithText("Partidos").performClick()
        waitForText("Próximos (")
        val card = hasText("Losa Deportiva Zamácola") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(card)
        composeRule.onNode(card).performClick()
        waitForText("Detalle del partido")

        // Aún no empieza: no se puede finalizar, pero sí iniciar ya.
        composeRule.onAllNodes(hasText("Finalizar partido") and hasClickAction()).assertCountEquals(0)
        val start = hasText("Iniciar partido ahora") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(start)
        composeRule.onNode(start).performClick()
        waitForText("¿Iniciar el partido ahora?")
        composeRule.onNode(hasText("Iniciar") and hasClickAction()).performClick()

        waitForText("¡Partido iniciado!")
        waitForText("antes de lo programado")
        composeRule.onAllNodes(start).assertCountEquals(0)
        val finish = hasText("Finalizar partido") and hasClickAction()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(finish)
        composeRule.onNode(finish).performClick()
        composeRule.onNode(hasText("Finalizar") and hasClickAction()).performClick()
        waitForText("Este partido ya se jugó")
    }
}
