package com.vapsa.fulbazo

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.ui.match.MatchCard
import com.vapsa.fulbazo.ui.match.MatchItem
import com.vapsa.fulbazo.ui.theme.FulbazoTheme
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MatchCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun availabilityDistinguishesOpenFullAndFinishedMatches() {
        val available = MatchItem(
            matchId = "m1",
            courtId = "c1",
            courtName = "Losa Deportiva Cayma",
            district = "Cayma",
            latitude = null,
            longitude = null,
            dateTime = LocalDateTime.of(2026, 11, 30, 18, 30),
            slots = 10,
            spotsLeft = 3,
            level = MatchLevel.ANY,
            status = MatchStatus.OPEN,
            hostNickname = "demo",
            isHost = false,
            isPlayer = false,
            description = "",
        )
        val match = mutableStateOf(available)
        composeRule.setContent { FulbazoTheme { MatchCard(match.value) } }

        composeRule.onNodeWithText("18:30").assertIsDisplayed()
        composeRule.onNodeWithText("Losa Deportiva Cayma").assertIsDisplayed()
        composeRule.onNodeWithText("Inscripciones abiertas").assertIsDisplayed()
        composeRule.onNodeWithText("3 de 10 cupos libres").assertIsDisplayed()

        composeRule.runOnIdle { match.value = available.copy(status = MatchStatus.FULL, spotsLeft = 0) }
        composeRule.onNodeWithText("Partido lleno").assertIsDisplayed()

        composeRule.runOnIdle { match.value = available.copy(status = MatchStatus.FINISHED) }
        composeRule.onNodeWithText("Partido jugado").assertIsDisplayed()
        composeRule.onNodeWithText("Inscripciones abiertas").assertDoesNotExist()
    }
}
