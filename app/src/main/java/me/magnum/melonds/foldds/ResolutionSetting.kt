package me.magnum.melonds.foldds

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import me.magnum.melonds.R
import javax.inject.Inject

/**
 * Single choice for how sharp 3D graphics are. Hides the fact that anything above the original resolution also needs a different renderer.
 */
class ResolutionSetting @Inject constructor(private val preferences: SharedPreferences, @ApplicationContext context: Context) {

    /** Whether the phone supports the version of OpenGL that is needed for anything other than the original resolution. */
    val isAvailable = (context.getSystemService<ActivityManager>()?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= OPENGL_ES_3_2

    enum class Resolution(val multiplier: Int) {
        ORIGINAL(1), X2(2), X3(3), X4(4), X5(5), X6(6);

        fun label(context: Context): String {
            return if (this == ORIGINAL) context.getString(R.string.resolution_original) else context.getString(R.string.resolution_multiplier, multiplier)
        }
    }

    var current: Resolution
        get() {
            if (!isAvailable || preferences.getString(KEY_RENDERER, RENDERER_SOFTWARE) == RENDERER_SOFTWARE) {
                return Resolution.ORIGINAL
            }
            val multiplier = preferences.getString(KEY_RESOLUTION, null)?.toIntOrNull() ?: 1
            return Resolution.entries.lastOrNull { it.multiplier <= multiplier } ?: Resolution.ORIGINAL
        }
        set(value) {
            val renderer = preferences.getString(KEY_RENDERER, RENDERER_SOFTWARE)
            preferences.edit {
                putString(KEY_RESOLUTION, value.multiplier.toString())
                if (value == Resolution.ORIGINAL) {
                    putString(KEY_RENDERER, RENDERER_SOFTWARE)
                } else if (renderer == RENDERER_SOFTWARE) {
                    // Keep the compute renderer if it was picked in the settings
                    putString(KEY_RENDERER, RENDERER_OPENGL)
                }
            }
        }

    private companion object {
        const val KEY_RENDERER = "video_renderer"
        const val KEY_RESOLUTION = "video_internal_resolution"
        const val RENDERER_SOFTWARE = "software"
        const val RENDERER_OPENGL = "opengl"
        const val OPENGL_ES_3_2 = 0x00030002
    }
}
