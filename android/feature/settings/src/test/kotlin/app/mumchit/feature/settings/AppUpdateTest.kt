package app.mumchit.feature.settings

import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateTest {
    @Test fun `Play가 알려 준 대로 보여줘요`() {
        assertEquals(UpdateState.AVAILABLE, nextUpdateState(UpdateState.UNKNOWN, UpdateAvailability.UPDATE_AVAILABLE))
        assertEquals(UpdateState.LATEST, nextUpdateState(UpdateState.UNKNOWN, UpdateAvailability.UPDATE_NOT_AVAILABLE))
        assertEquals(UpdateState.LATEST, nextUpdateState(UpdateState.AVAILABLE, UpdateAvailability.UPDATE_NOT_AVAILABLE))
    }

    @Test fun `확인하지 못하면 최신이라고 하지 않아요`() {
        assertEquals(UpdateState.UNKNOWN, nextUpdateState(UpdateState.UNKNOWN, UpdateAvailability.UNKNOWN))
        assertEquals(UpdateState.UNKNOWN, nextUpdateState(UpdateState.LATEST, UpdateAvailability.UNKNOWN))
    }

    @Test fun `새 버전이 있다고 확인한 뒤에는 연결이 끊겨도 안내를 남겨요`() {
        assertEquals(UpdateState.AVAILABLE, nextUpdateState(UpdateState.AVAILABLE, UpdateAvailability.UNKNOWN))
    }
}
