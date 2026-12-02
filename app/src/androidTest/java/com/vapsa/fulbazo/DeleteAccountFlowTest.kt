package com.vapsa.fulbazo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Eliminar la cuenta desde Perfil, con el repositorio falso. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class DeleteAccountFlowTest {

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

    private fun login(password: String = "demo123") {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput(password)
        composeRule.onNodeWithText("Iniciar sesión").performClick()
    }

    @Test
    fun deleteAccount_asksPassword_thenReturnsToLogin() {
        login()
        waitForText("Partidos cercanos")
        composeRule.onNodeWithText("Perfil").performClick()
        waitForText("Editar perfil")

        composeRule.onNode(hasText("Eliminar cuenta") and hasClickAction()).performScrollTo().performClick()
        waitForText("No se puede deshacer")

        // Contraseña equivocada: avisa y no borra nada.
        val passwordField = hasText("Contraseña") and hasSetTextAction()
        composeRule.onNode(passwordField).performTextInput("incorrecta")
        composeRule.onNodeWithText("Eliminar mi cuenta").performClick()
        waitForText("No se pudo confirmar tu contraseña")

        composeRule.onNode(passwordField).performTextClearance()
        composeRule.onNode(passwordField).performTextInput("demo123")
        composeRule.onNodeWithText("Eliminar mi cuenta").performClick()

        // Vuelve al Login y la cuenta ya no existe.
        waitForText("Iniciar sesión")
        login()
        waitForText("Correo o contraseña incorrectos")
    }
}
