package app.voxlocal.data.download

import android.app.Application
import android.content.Intent
import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ModelDownloadServiceTest {
    @Test
    fun startCommandIsNotStickyAndTimeoutDoesNotStartAnotherService() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(context, ModelDownloadService::class.java).putExtra(EXTRA_MODEL_ID, "speech-small")
        val service = Robolectric.buildService(ModelDownloadService::class.java, intent).create().get()
        assertEquals(android.app.Service.START_NOT_STICKY, service.onStartCommand(intent, 0, 1))
        service.onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        service.onTimeout(1)
        assertNull(shadowOf(service).nextStartedService)
    }
}
