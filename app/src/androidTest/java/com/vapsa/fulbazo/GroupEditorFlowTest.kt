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
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Crear un grupo: escribir el nombre, elegir integrantes y guardarlo. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class GroupEditorFlowTest {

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

    @Test
    fun newGroup_acceptsANameAndIsSaved() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")

        composeRule.onNodeWithText("Amigos").performClick()
        waitForText("Mi comunidad")
        composeRule.onNode(hasText("Grupos") and hasClickAction()).performClick()
        composeRule.onNode(hasText("Nuevo grupo") and hasClickAction()).performClick()
        waitForText("Nombre del grupo")

        composeRule.onNode(hasText("Nombre del grupo") and hasSetTextAction()).performTextInput("Los del sábado")
        waitForText("Los del sábado")
        composeRule.onNodeWithText("carlitos10").performScrollTo().performClick()
        composeRule.onNode(hasText("Guardar") and hasClickAction()).performScrollTo().performClick()

        // Vuelve a Amigos con el grupo nuevo en la lista.
        waitForText("Los del sábado")
        waitForText("Mi comunidad")
    }
}
