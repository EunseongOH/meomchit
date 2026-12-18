package app.mumchit.feature.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSelectionTest {
    @Test fun `한도 전에는 더 고를 수 있어요`() = assertTrue(AppSelection.canSelectMore(2, limit = 3))

    @Test fun `한도에 닿으면 고르지 않은 앱은 막혀요`() {
        assertTrue(AppSelection.isDisabled(isSelected = false, selectedCount = 3, limit = 3))
        assertFalse(AppSelection.isDisabled(isSelected = true, selectedCount = 3, limit = 3))
    }

    @Test fun `한도가 없으면 막지 않아요`() = assertFalse(AppSelection.isDisabled(false, 50, limit = null))
}
