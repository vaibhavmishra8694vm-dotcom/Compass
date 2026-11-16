package com.example

import android.content.Context
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import com.example.sensors.PhonePosture
import com.example.sensors.computeHeadingFromRotationMatrix
import com.example.utils.PermissionManager
import com.example.utils.PermissionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Compass", appName)
  }

  @Test
  fun `main activity launches without class resolution errors`() {
    val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
    controller.setup()
    assertNotNull(controller.get())
  }

  @Test
  fun `permission manager tracks camera location and sensor states safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val permissionManager = PermissionManager(context)
    permissionManager.refresh()
    assertNotNull(permissionManager.cameraPermissionState.value)
    assertNotNull(permissionManager.locationPermissionState.value)
    assertEquals(PermissionState.Granted, permissionManager.sensorPermissionState.value)
  }

  @Test
  fun `upright heading with Android SensorManager returns 180 when facing south and 0 when facing north`() {
    // Upright portrait facing South (back camera -Z_device = (0, -1, 0), +Z_device = (0, +1, 0), +X_device = (-1, 0, 0), +Y_device = (0, 0, +1))
    val uprightSouth = floatArrayOf(
      -1f, 0f, 0f,
      0f, 0f, 1f,
      0f, 1f, 0f,
    )
    assertEquals(
      180f,
      computeHeadingFromRotationMatrix(uprightSouth, PhonePosture.UPRIGHT, Surface.ROTATION_0),
      0.5f,
    )

    // Upright portrait facing North (back camera -Z_device = (0, +1, 0), +Z_device = (0, -1, 0), +X_device = (+1, 0, 0), +Y_device = (0, 0, +1))
    val uprightNorth = floatArrayOf(
      1f, 0f, 0f,
      0f, 0f, -1f,
      0f, 1f, 0f,
    )
    assertEquals(
      0f,
      computeHeadingFromRotationMatrix(uprightNorth, PhonePosture.UPRIGHT, Surface.ROTATION_0),
      0.5f,
    )
  }

  @Test
  fun `permission request codes fit in 16 bits and onRequestPermissionsResult increments permissionRevision`() {
    assertEquals(0, PermissionManager.REQUEST_CODE_LOCATION and 0xFFFF0000.toInt())
    assertEquals(0, PermissionManager.REQUEST_CODE_CAMERA and 0xFFFF0000.toInt())

    val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
    controller.setup()
    val activity = controller.get()

    val before = activity.permissionRevision.value
    activity.onRequestPermissionsResult(
      PermissionManager.REQUEST_CODE_LOCATION,
      arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION),
      intArrayOf(android.content.pm.PackageManager.PERMISSION_GRANTED),
    )
    assertEquals(before + 1, activity.permissionRevision.value)
  }
}
