package app.fitdash.ui.pages

import app.fitdash.metrics.ReadinessResult
import app.fitdash.ui.PreviewData
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadoutTest {
    private val empty = PreviewData.today(9).copy(readiness = ReadinessResult.NoData)

    @Test
    fun `an empty today says it is reading until the read ends`() {
        assertEquals("Reading your latest data from Health Connect…", readout(empty, phoneOnly = false, refreshing = true))
        assertEquals("No data for last night. Sync your watch, then pull down to refresh.", readout(empty, phoneOnly = false, refreshing = false))
    }
}
