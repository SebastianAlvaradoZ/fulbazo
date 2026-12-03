package com.vapsa.fulbazo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * Prueba de punta a punta: Perfil → Mis estadísticas → guardar → Perfil actualizado.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MyStatsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var backgroundJobs: AppBackgroundJobs

    @Before
    fun setUp() {
        hiltRule.inject()
        backgroundJobs.start()
        grantAppPermissions()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun loginAsDemoAndOpenProfile() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction())
            .performTextInput("demo@fulbazo.com")
        val password = composeRule.onNode(hasText("Contraseña") and hasSetTextAction())
        password.performTextInput("demo123")
        password.performImeAction()
        waitForText("Perfil")
        composeRule.onNodeWithText("Perfil").performClick()
        waitForText("Editar mis estadísticas")
    }

    @Test
    fun profile_showsNicknameAndBothStatsCards() {
        loginAsDemoAndOpenProfile()

        composeRule.onNodeWithText("demo").assertIsDisplayed()
        composeRule.onNodeWithText("Cómo me veo").assertIsDisplayed()
        composeRule.onNodeWithText("Cómo me ven").assertIsDisplayed()
        composeRule.onNodeWithText("6 calificaciones").assertIsDisplayed()
    }

    @Test
    fun becomingGoalkeeper_showsGoalkeeperSkills_andSavesToProfile() {
        loginAsDemoAndOpenProfile()
        composeRule.onNodeWithText("Editar mis estadísticas").performScrollTo().performClick()
        waitForText("Habilidades de campo")

        composeRule.onNodeWithText("Habilidades de arquero").assertDoesNotExist()

        // Arquero como posición principal: aparecen sus habilidades.
        composeRule.onAllNodesWithText("Arquero")[0].performScrollTo().performClick()
        composeRule.onNodeWithText("Habilidades de arquero").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Guardar").performScrollTo().performClick()
        waitForText("Estadísticas guardadas")

        composeRule.onNodeWithContentDescription("Volver").performClick()
        waitForText("Cómo me veo")
        composeRule.onAllNodesWithText("Como arquero")[0].assertIsDisplayed()
    }
}
