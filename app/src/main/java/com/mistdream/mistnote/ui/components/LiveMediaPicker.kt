package com.mistdream.mistnote.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/**
 * Opens the system Gallery via ACTION_PICK (querying live MediaStore directly instead of Android
 * PhotoPicker's lagging sync cache) so newly captured screenshots and saved images appear on the
 * very first open, with a graceful fallback to GetContent if no Gallery activity handles ACTION_PICK.
 */
@Composable
fun rememberLiveImagePickerLauncher(
    onImagePicked: (Uri) -> Unit
): () -> Unit {
    val fallbackGetContent = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onImagePicked(uri)
    }

    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri != null) onImagePicked(uri)
    }

    return {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        }
        try {
            pickLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            fallbackGetContent.launch("image/*")
        }
    }
}
