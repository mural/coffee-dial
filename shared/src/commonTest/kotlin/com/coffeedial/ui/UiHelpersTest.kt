package com.coffeedial.ui

import com.coffeedial.domain.BrewMethod
import com.coffeedial.domain.DialInContext
import com.coffeedial.domain.MilkFoam
import com.coffeedial.domain.RoastLevel
import com.coffeedial.domain.ShotDraft
import com.coffeedial.domain.StrengthGoal
import com.coffeedial.domain.TasteImpression
import com.coffeedial.domain.TasteProfile
import com.coffeedial.scale.BookooLinkSnapshot
import com.coffeedial.scale.BookooLinkStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class UiHelpersTest {
    @Test fun prettyRoundsAndStripsTrailingZero() {
        assertEquals("18", 18.0.pretty())
        assertEquals("18.5", 18.5.pretty())
        assertEquals("18.6", 18.56.pretty())
        assertEquals("0", 0.0.pretty())
    }

    @Test fun timestampFormatsTodayYesterdayAndOlderDatesWithOffsets() {
        val now = Instant.parse("2026-12-11T15:30:00Z")
        val utc = TimeZone.UTC
        val art = TimeZone.of("America/Argentina/Buenos_Aires")

        assertEquals(
            "Hoy 14:05",
            timestamp(Instant.parse("2026-12-11T14:05:00Z").toEpochMilliseconds(), now, utc, SpanishStrings)
        )
        assertEquals(
            "Yesterday 09:00",
            timestamp(Instant.parse("2026-12-10T09:00:00Z").toEpochMilliseconds(), now, utc, EnglishStrings)
        )
        assertEquals(
            "Tue 01/12 10:15",
            timestamp(Instant.parse("2026-12-01T10:15:00Z").toEpochMilliseconds(), now, utc, EnglishStrings)
        )
        assertEquals(
            "Mon 01/12/2025 10:15",
            timestamp(Instant.parse("2025-12-01T10:15:00Z").toEpochMilliseconds(), now, utc, EnglishStrings)
        )
        assertEquals(
            "Hoy · 14:05",
            compactShotStamp(
                Instant.parse("2026-12-11T14:05:00Z").toEpochMilliseconds(),
                now,
                utc,
                SpanishStrings
            )
        )
        assertEquals(
            "Hoy 11:05 (gmt -3)",
            timestamp(Instant.parse("2026-12-11T14:05:00Z").toEpochMilliseconds(), now, art, SpanishStrings)
        )
    }

    @Test fun draftSaverRoundTripsFullDraft() {
        val original = ShotDraft(
            beanName = "Huila",
            roaster = "Tostadores",
            dose = "18.5",
            output = "37",
            seconds = "28",
            grind = "12",
            temperature = "93",
            milk = "80",
            machine = "Linea",
            notes = "Sweet",
            rating = 5,
            extraWater = "10",
            style = "Latte",
            cup = "Ceramic",
            firstDrop = "7",
            taste = TasteProfile(
                impression = TasteImpression.BALANCED,
                body = 4,
                acidity = 3,
                bitterness = 2
            ),
            dialIn = DialInContext(
                method = BrewMethod.ESPRESSO,
                roast = RoastLevel.MEDIUM,
                goal = StrengthGoal.BALANCED,
                grinder = "Niche"
            ),
            machineId = "m1",
            cupId = "c1",
            grinder = "Niche",
            grinderId = "g1",
            milkFoam = MilkFoam.MEDIUM,
            tags = listOf("Morning", "Sweet")
        )

        val saved = with(DraftSaver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(original)
        }
        val restored = DraftSaver.restore(saved!!)

        assertEquals(original, restored)
    }

    @Test fun bookooLinkSnapshotDefaultsAreOff() {
        val snap = BookooLinkSnapshot()
        assertEquals(BookooLinkStatus.Off, snap.status)
        assertNull(snap.name)
        assertNull(snap.weight)
        assertEquals(8, BookooLinkStatus.entries.size)
    }
}
