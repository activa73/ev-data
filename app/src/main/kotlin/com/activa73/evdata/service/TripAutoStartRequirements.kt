package com.activa73.evdata.service

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.activa73.evdata.domain.model.TripAutoStartFailureReason

data class TripAutoStartPermissionState(
    val fineLocationGranted: Boolean = false,
    val locationEnabled: Boolean = false,
    val backgroundLocationGranted: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val notificationsEnabled: Boolean = false,
) {
    val canStartInBackground: Boolean
        get() = fineLocationGranted &&
            locationEnabled &&
            backgroundLocationGranted &&
            ignoringBatteryOptimizations

    val isReady: Boolean
        get() = canStartInBackground && notificationsEnabled
}

object TripAutoStartRequirements {

    fun check(context: Context): TripAutoStartPermissionState {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val locationEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
                ?.isLocationEnabled == true
        } else {
            true
        }
        val backgroundLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val batteryExempt = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        return TripAutoStartPermissionState(
            fineLocationGranted = fineLocation,
            locationEnabled = locationEnabled,
            backgroundLocationGranted = backgroundLocation,
            ignoringBatteryOptimizations = batteryExempt,
            notificationsEnabled = notifications,
        )
    }

    /** Vrai lorsque l'application a une activité visible (les limitations d'arrière-plan ne s'appliquent pas). */
    fun isAppInForeground(): Boolean {
        val processInfo = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(processInfo)
        return processInfo.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}

fun tripAutoStartFailureMessage(reason: TripAutoStartFailureReason): String = when (reason) {
    TripAutoStartFailureReason.LOCATION_DISABLED ->
        "La localisation du téléphone est désactivée. Activez-la dans les réglages Android."
    TripAutoStartFailureReason.LOCATION_PERMISSION ->
        "La localisation précise n'est pas autorisée pour EV Data. " +
            "Ouvrez Réglages avancés pour l'autoriser."
    TripAutoStartFailureReason.BACKGROUND_LOCATION_PERMISSION ->
        "Android exige la localisation « à tout moment » pour démarrer un trajet " +
            "en arrière-plan. Ouvrez Réglages avancés pour l'autoriser."
    TripAutoStartFailureReason.BACKGROUND_RESTRICTED ->
        "Android bloque le démarrage en arrière-plan. Désactivez l'optimisation " +
            "batterie pour EV Data dans Réglages avancés."
    TripAutoStartFailureReason.SERVICE_START_REFUSED,
    TripAutoStartFailureReason.SERVICE_FOREGROUND_REFUSED,
    TripAutoStartFailureReason.UNKNOWN ->
        "Android a refusé le démarrage automatique en arrière-plan. Vérifiez la " +
            "localisation « à tout moment » et l'optimisation batterie dans Réglages avancés."
}
