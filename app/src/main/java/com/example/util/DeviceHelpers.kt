package com.example.util

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationCheckResult(
    val message: String,
    val areaLabel: String,
    val inServiceArea: Boolean
)

object DeviceHelpers {
    // Nagapattinam central coordinates (611001)
    private const val NAGAPATTINAM_LAT = 10.7672
    private const val NAGAPATTINAM_LNG = 79.8449
    private const val SERVICE_RADIUS_KM = 25.0

    @SuppressLint("MissingPermission")
    suspend fun checkDeliveryLocation(context: Context): LocationCheckResult = withContext(Dispatchers.IO) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext LocationCheckResult(
                message = "Location service unavailable on this device.",
                areaLabel = "",
                inServiceArea = false
            )

        val location = getBestLastKnownLocation(locationManager)
            ?: return@withContext LocationCheckResult(
                message = "Could not detect GPS yet. You can still type your Nagapattinam address at checkout.",
                areaLabel = "Nagapattinam 611001",
                inServiceArea = true
            )

        val distanceKm = haversineKm(
            location.latitude,
            location.longitude,
            NAGAPATTINAM_LAT,
            NAGAPATTINAM_LNG
        )
        val address = reverseGeocode(context, location.latitude, location.longitude)
        val areaLabel = buildAreaLabel(address)
        val postalCode = address?.postalCode.orEmpty()
        val isNagapattinamMatch =
            distanceKm <= SERVICE_RADIUS_KM ||
                postalCode.startsWith("611") ||
                areaLabel.contains("Nagapattinam", ignoreCase = true)

        if (isNagapattinamMatch) {
            val where = if (areaLabel.isNotBlank()) areaLabel else "Nagapattinam"
            LocationCheckResult(
                message = "Delivery available in $where (${"%.1f".format(distanceKm)} km from market).",
                areaLabel = where,
                inServiceArea = true
            )
        } else {
            val where = if (areaLabel.isNotBlank()) areaLabel else "your current area"
            LocationCheckResult(
                message = "You appear to be in $where (${"%.0f".format(distanceKm)} km away). Standard delivery covers Nagapattinam 611001.",
                areaLabel = where,
                inServiceArea = false
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(manager: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers.mapNotNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.minByOrNull { it.accuracy }
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(lat, lng, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lng, 1)?.firstOrNull() }.getOrNull()
        }
    }

    private fun buildAreaLabel(address: Address?): String {
        if (address == null) return ""
        val parts = listOfNotNull(
            address.subLocality?.takeIf { it.isNotBlank() },
            address.locality?.takeIf { it.isNotBlank() },
            address.postalCode?.takeIf { it.isNotBlank() }
        ).distinct()
        return parts.joinToString(", ")
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    fun launchWhatsAppOrder(
        context: Context,
        message: String,
        phoneDigits: String
    ): Boolean {
        val encoded = URLEncoder.encode(message, "UTF-8")
        if (phoneDigits.length >= 10) {
            val normalizedPhone = if (phoneDigits.length == 10) "91$phoneDigits" else phoneDigits
            val uri = Uri.parse("https://wa.me/$normalizedPhone?text=$encoded")
            val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, viewIntent)) return true
        }

        val whatsAppPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in whatsAppPackages) {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, waIntent)) return true
        }

        // Graceful fallback to Android share sheet if WhatsApp isn't installed
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(shareIntent, "Send order via WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStart(context, chooser)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
