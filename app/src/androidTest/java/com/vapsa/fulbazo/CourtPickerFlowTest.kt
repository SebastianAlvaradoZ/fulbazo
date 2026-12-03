package com.vapsa.fulbazo

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import com.vapsa.fulbazo.domain.repository.MatchRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Selector de losa de Crear partido y el aviso cuando la losa ya está ocupada a esa hora. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class CourtPickerFlowTest {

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

    private fun openCreateMatch() {
        composeRule.onNode(hasText("Correo electrónico") and hasSetTextAction()).performTextInput("demo@fulbazo.com")
        composeRule.onNode(hasText("Contraseña") and hasSetTextAction()).performTextInput("demo123")
        composeRule.onNode(hasText("Iniciar sesión") and hasClickAction()).performClick()
        waitForText("Partidos cercanos")
        composeRule.onNodeWithText("Crear partido", useUnmergedTree = true).performClick()
        waitForText("Serás el anfitrión")
    }

    @Test
    fun districtFilter_narrowsTheList_andChoosingFillsTheField() {
        openCreateMatch()
        composeRule.onNodeWithText("Losa").performClick()
        waitForText("Elegir losa")
        waitForText("8 losas")

        composeRule.onNode(hasText("Cayma") and hasClickAction()).performClick()
        waitForText("1 losa")
        composeRule.onNode(hasText("Losa Deportiva Cayma") and hasClickAction()).performClick()

        waitForText("Losa Deportiva Cayma · Cayma")
    }

    @Test
    fun courtAlreadyTaken_showsTheTimes_andDisablesCreate() {
        // Otro anfitrión ya tiene Sachaca mañana de 6:00 a 7:30 p. m.
        runBlocking {
            matchRepository.createMatch(
                "carlos",
                NewMatch("losa-sachaca", LocalDate.now().plusDays(1).atTime(18, 0), slots = 10, level = MatchLevel.ANY),
            ).getOrThrow()
        }
        openCreateMatch()
        composeRule.pickTomorrowAt("18:00")
        composeRule.pickCourt(query = "sachaca", courtName = "Losa Deportiva Sachaca")

        waitForText("Esta losa ya tiene un partido de 6:00")
        // En la grilla, las 18:00 quedan en rojo y no se pueden tocar.
        composeRule.onNode(hasText("18:00") and hasStateDescription("Losa ocupada")).performScrollTo().assertIsNotEnabled()
        waitForText("Las horas en rojo ya tienen un partido en esta losa.")
        val create = hasText("Crear partido") and hasClickAction()
        composeRule.onNode(create).performScrollTo().assertIsNotEnabled()

        // Con otra losa libre a esa hora, ya se puede crear.
        composeRule.onNodeWithText("Losa").performScrollTo()
        composeRule.pickCourt(query = "cayma", courtName = "Losa Deportiva Cayma")
        composeRule.onNode(create).performScrollTo().assertIsEnabled()
    }
}
