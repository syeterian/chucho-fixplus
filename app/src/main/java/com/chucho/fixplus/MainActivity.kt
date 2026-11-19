package com.chucho.fixplus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.chucho.fixplus.editor.EditorViewModel
import com.chucho.fixplus.io.ImageIO
import com.chucho.fixplus.ui.ChuchoTheme
import com.chucho.fixplus.ui.EditorScreen
import com.chucho.fixplus.ui.HomeScreen

class MainActivity : ComponentActivity() {
    private val vm: EditorViewModel by viewModels()
    private var editing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        editing = vm.hasImage
        handleIntent(intent)

        setContent {
            ChuchoTheme {
                var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
                var autoAfterOpen by rememberSaveable { mutableStateOf(false) }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    val auto = autoAfterOpen
                    autoAfterOpen = false
                    if (uri != null) vm.open(uri) { ok ->
                        editing = ok
                        if (ok && auto) vm.startTool(com.chucho.fixplus.editor.ToolId.AUTO)
                    }
                }
                val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
                    val u = cameraUri
                    if (ok && u != null) vm.open(u) { opened -> editing = opened }
                }
                val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    vm.loadRecent()
                }

                if (editing && vm.hasImage) {
                    EditorScreen(vm, onExit = { vm.close(); editing = false })
                } else {
                    HomeScreen(
                        busy = vm.busy != null,
                        recent = vm.recent,
                        onGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onAuto = {
                            autoAfterOpen = true
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onRecent = { u -> vm.open(u) { ok -> editing = ok } },
                        onCamera = {
                            val u = ImageIO.newCameraUri(this)
                            cameraUri = u
                            camera.launch(u)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** "Share to Chucho Fix+" / "Edit with" from the gallery. */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_EDIT, Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null) {
            intent.action = null
            vm.open(uri) { ok -> editing = ok }
        }
    }
}
