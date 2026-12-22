package com.aistudio.mynaatnotebook.data.drive

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.work.impl.foreground.SystemForegroundService
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveSyncManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `manifest declares dataSync foreground service permission and WorkManager service type`() {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
        )
        val permissions = packageInfo.requestedPermissions.orEmpty().toSet()
        assertTrue("android.permission.FOREGROUND_SERVICE_DATA_SYNC" in permissions)
        assertTrue("android.permission.POST_NOTIFICATIONS" in permissions)

        val service = context.packageManager.getServiceInfo(
            ComponentName(context, SystemForegroundService::class.java),
            0
        )
        assertTrue(
            (service.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) != 0
        )
    }
}
