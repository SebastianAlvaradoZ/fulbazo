package com.vapsa.fulbazo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.vapsa.fulbazo.ui.match.create.COURT_PICKER_LIST_TAG
import com.vapsa.fulbazo.ui.match.create.COURT_PICKER_SEARCH_TAG

/**
 * En Crear partido: abre el selector de losa, busca [query] y elige la losa [courtName]
 * de la lista de resultados.
 */
fun ComposeTestRule.pickCourt(query: String, courtName: String) {
    onNodeWithText("Losa").performClick()
    waitUntil(5_000) { onAllNodes(hasTestTag(COURT_PICKER_SEARCH_TAG)).fetchSemanticsNodes().isNotEmpty() }
    onNode(hasTestTag(COURT_PICKER_SEARCH_TAG)).performTextInput(query)
    onNode(hasTestTag(COURT_PICKER_LIST_TAG)).performScrollToNode(hasText(courtName))
    onNode(hasText(courtName) and hasClickAction()).performClick()
    // El selector se cierra y el campo muestra la losa elegida.
    waitUntil(5_000) { onAllNodes(hasText("$courtName · ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
}
