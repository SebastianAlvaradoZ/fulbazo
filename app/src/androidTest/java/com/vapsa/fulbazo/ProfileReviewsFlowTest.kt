package com.vapsa.fulbazo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.domain.repository.CommentRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** En Mi perfil se ven los comentarios recibidos y el resumen de IA. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ProfileReviewsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var commentRepository: CommentRepository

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

    private fun openMyProfile() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")
        composeRule.onNode(hasText("Perfil") and hasClickAction()).performClick()
        waitForText("Lo que dicen de ti")
        composeRule.onNodeWithText("Lo que dicen de ti").performScrollTo()
    }

    @Test
    fun withThreeComments_showsThemAndTheAiSummary() {
        runBlocking {
            commentRepository.saveComment("match-a", "carlos", "demo", "Gran arquero, ataja todo").getOrThrow()
            commentRepository.saveComment("match-b", "maria", "demo", "Siempre llega puntual").getOrThrow()
            commentRepository.saveComment("match-c", "valeria", "demo", "Mucha garra en la cancha").getOrThrow()
        }
        openMyProfile()

        waitForText("Sus compañeros destacan a")
        waitForText("Comentarios (3)")
        composeRule.onNodeWithText("Gran arquero, ataja todo").performScrollTo()
        composeRule.onNodeWithText("carlitos10").performScrollTo()
    }

    @Test
    fun withoutComments_explainsHowManyAreNeeded() {
        openMyProfile()

        waitForText("Necesitas 3 comentarios para tu resumen de IA")
        waitForText("Todavía no te dejaron comentarios")
    }
}
