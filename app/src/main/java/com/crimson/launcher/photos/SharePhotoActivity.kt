package com.crimson.launcher.photos

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.crimson.launcher.domain.WallpaperMode
import com.crimson.launcher.launcher.CrimsonApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Receives one shared image, stores a private downsampled copy and makes it the Crimson home photo. */
class SharePhotoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        val app = application as CrimsonApp
        if (uri == null) { finish(); return }
        // Read access is granted only to this activity's intent, so copy before finishing.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            app.photoStoreReady = true
            val id = app.photoStore.import(uri)
            if (id == null) { Toast.makeText(applicationContext, "COULD NOT READ THAT IMAGE", Toast.LENGTH_SHORT).show(); finish(); return@launch }
            withContext(Dispatchers.IO) {
                app.settingsRepository.update { s -> s.copy(wallpaper = WallpaperMode.PHOTO, photos = s.photos.copy(homePhoto = id, homeTransform = com.crimson.launcher.domain.PhotoTransform())) }
            }
            Toast.makeText(applicationContext, "SET AS CRIMSON HOME PHOTO", Toast.LENGTH_SHORT).show()
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
    }
}
