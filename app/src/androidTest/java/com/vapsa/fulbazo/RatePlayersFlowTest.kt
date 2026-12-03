package com.vapsa.fulbazo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.domain.repository.RatingDraftRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * Prueba de punta a punta: evaluar a un compañero desde el historial.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RatePlayersFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var backgroundJobs: AppBackgroundJobs

    /** Los borradores viven en el teléfono (DataStore real): se limpian antes de cada prueba. */
    @Inject
    lateinit var draftRepository: RatingDraftRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        backgroundJobs.start()
        grantAppPermissions()
        runBlocking {
            listOf("maria", "carlos", "valeria").forEach { draftRepository.deleteDraft("match-past-selva", "demo", it) }
        }
    }

    private fun openRatingOfSelvaAlegre() {
        composeRule.onNodeWithText("Partidos").performClick()
        waitForText("Historial (")
        composeRule.onNodeWithText("Historial (3)").performClick()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Evaluar jugadores"))
        composeRule.onAllNodes(hasText("Evaluar jugadores") and hasClickAction())[0].performClick()
        waitForText("Evaluaste a ")
    }

    @Test
    fun leavingMidRating_keepsTheDraft_untilItIsSent() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction())
            .performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNodeWithText("Iniciar sesión").performClick()
        waitForText("Partidos cercanos")
        openRatingOfSelvaAlegre()

        // Empieza a evaluar a mari.gol como arquera y escribe un comentario.
        composeRule.onAllNodes(hasText("Evaluar") and hasClickAction())[0].performClick()
        waitForText("Evaluar a mari.gol")
        composeRule.onNodeWithText("Arquero").performClick()
        waitForText("Atajadas")
        composeRule.onNode(hasSetTextAction()).performScrollTo().performTextInput("Ataja todo")

        // Sale por error: cierra la hoja y deja la pantalla.
        // (el primer Atrás puede solo cerrar el teclado)
        repeat(3) {
            if (composeRule.onAllNodesWithText("Atajadas").fetchSemanticsNodes().isNotEmpty()) {
                Espresso.pressBack()
                composeRule.waitForIdle()
            }
        }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Atajadas").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithContentDescription("Volver").performClick()
        waitForText("Historial (")

        // Al volver, lo que llevaba sigue ahí.
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Evaluar jugadores"))
        composeRule.onAllNodes(hasText("Evaluar jugadores") and hasClickAction())[0].performClick()
        waitForText("Borrador sin enviar")
        composeRule.onNode(hasText("Continuar") and hasClickAction()).performClick()
        waitForText("Atajadas")
        waitForText("Ataja todo")

        // Al enviarla, el borrador desaparece.
        composeRule.onNodeWithText("Guardar evaluación").performScrollTo().performClick()
        waitForText("Evaluado como arquero")
        check(composeRule.onAllNodesWithText("Borrador sin enviar").fetchSemanticsNodes().isEmpty())
    }

    private fun waitForText(text: String, timeoutMillis: Long = 5_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun history_rateTeammateAsGoalkeeper() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction())
            .performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNodeWithText("Iniciar sesión").performClick()
        waitForText("Partidos cercanos")

        composeRule.onNodeWithText("Partidos").performClick()
        waitForText("Historial (")
        composeRule.onNodeWithText("Historial (3)").performClick()

        // El primer partido del historial es el de Selva Alegre (mari.gol, carlitos10 y vale9).
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Evaluar jugadores"))
        composeRule.onAllNodes(hasText("Evaluar jugadores") and hasClickAction())[0].performClick()
        waitForText("Evaluaste a ")

        composeRule.onNode(hasText("vale9")).assertIsDisplayed()
        composeRule.onAllNodes(hasText("Evaluar") and hasClickAction())[0].performClick()
        waitForText("Evaluar a ")

        composeRule.onNodeWithText("Arquero").performClick()
        waitForText("Atajadas")
        composeRule.onNodeWithText("Guardar evaluación").performScrollTo().performClick()

        waitForText("Evaluado como arquero")
    }
}
