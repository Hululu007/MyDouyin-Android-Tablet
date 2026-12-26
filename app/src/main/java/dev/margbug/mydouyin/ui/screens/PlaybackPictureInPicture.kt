package dev.margbug.mydouyin.ui.screens

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.util.Rational
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable

@Composable
internal fun playbackPictureInPicture(
    enabled: Boolean,
    width: Int = 16,
    height: Int = 9
): (() -> Unit)? {
    val activity = LocalActivity.current ?: return null
    if (!enabled || LocalPlatformPictureInPicture.current ||
        !activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return null
    return {
        val aspect = if (width > 0 && height > 0) width.toDouble() / height else 16.0 / 9.0
        val ratio = when {
            aspect < 100.0 / 239 -> Rational(100, 239)
            aspect > 239.0 / 100 -> Rational(239, 100)
            width > 0 && height > 0 -> Rational(width, height)
            else -> Rational(16, 9)
        }
        val entered = runCatching {
            activity.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        }.getOrDefault(false)
        if (!entered) Toast.makeText(activity, "系统暂时无法进入画中画", Toast.LENGTH_SHORT).show()
    }
}
