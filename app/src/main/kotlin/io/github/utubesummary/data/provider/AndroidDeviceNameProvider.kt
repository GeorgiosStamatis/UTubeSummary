package io.github.utubesummary.data.provider

import android.os.Build
import io.github.utubesummary.domain.provider.DeviceNameProvider
import javax.inject.Inject

/** The phone model, as the first suggestion for this device's name in the sync. */
class AndroidDeviceNameProvider @Inject constructor() : DeviceNameProvider {
    override fun defaultName(): String = Build.MODEL.orEmpty().ifBlank { "Android" }
}
