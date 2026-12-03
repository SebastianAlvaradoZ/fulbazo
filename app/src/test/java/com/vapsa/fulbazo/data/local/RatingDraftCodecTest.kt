package com.vapsa.fulbazo.data.local

import com.vapsa.fulbazo.domain.model.FieldSkill
import com.vapsa.fulbazo.domain.model.GoalkeeperSkill
import com.vapsa.fulbazo.domain.model.MatchRole
import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatingDraftCodecTest {

    @Test
    fun draft_roundTrips_withSpecialCharactersInTheComment() {
        val draft = SavedRatingDraft(
            role = MatchRole.GOALKEEPER,
            fieldSkills = mapOf(FieldSkill.SPEED to 4),
            goalkeeperSkills = mapOf(GoalkeeperSkill.SAVES to 5),
            comment = "Ataja \"todo\", ñandú | {json} 😄",
        )
        assertEquals(draft, RatingDraftCodec.decode(RatingDraftCodec.encode(draft)))
    }

    @Test
    fun damagedText_isIgnored() {
        assertNull(RatingDraftCodec.decode("no es json"))
        assertNull(RatingDraftCodec.decode("""{"rol":"DELANTERO"}"""))
    }
}
