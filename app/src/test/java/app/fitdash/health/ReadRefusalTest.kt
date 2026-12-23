package app.fitdash.health

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadRefusalTest {
    @Test fun `quota and background refusals stop the read from being saved`() {
        assertTrue(isReadRefusal("android.health.connect.HealthConnectException: API call quota exceeded, availableQuota: -6088.9 requested: 1"))
        assertTrue(isReadRefusal("Caller must be in foreground to call this method"))
    }

    @Test fun `an unsupported type does not`() {
        assertFalse(isReadRefusal("Skin temperature is not supported"))
        assertFalse(isReadRefusal(null))
    }
}
