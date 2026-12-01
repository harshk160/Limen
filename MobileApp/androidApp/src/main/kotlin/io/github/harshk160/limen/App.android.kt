package io.github.harshk160.limen

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.harshk160.limen.payment.LocalUpiLauncher
import io.github.harshk160.limen.payment.UpiLaunchResult
import io.github.harshk160.limen.payment.UpiLauncher
import io.github.harshk160.limen.root.App
import io.github.harshk160.limen.root.AppInitializer
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import org.koin.android.ext.koin.androidContext

class AndroidApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppInitializer.initialize {
            androidContext(this@AndroidApp)
        }
    }
}

class AppActivity : ComponentActivity() {
    private var pendingUpiCallback: ((UpiLaunchResult) -> Unit)? = null

    private val upiActivityResultLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingUpiCallback
            pendingUpiCallback = null
            callback?.invoke(
                UpiLaunchResult.Returned(
                    activityOk = result.resultCode == RESULT_OK,
                    response = result.data?.getStringExtra("response"),
                ),
            )
        }

    private val upiLauncher: UpiLauncher =
        object : UpiLauncher {
            override fun launch(
                uri: String,
                onResult: (UpiLaunchResult) -> Unit,
            ) {
                // Only one UPI launch may be in flight at a time.
                if (pendingUpiCallback != null) return

                val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                if (upiIntent.resolveActivity(packageManager) == null) {
                    onResult(UpiLaunchResult.NoUpiApp)
                    return
                }

                pendingUpiCallback = onResult
                val chooser = Intent.createChooser(upiIntent, "Pay with")
                try {
                    upiActivityResultLauncher.launch(chooser)
                } catch (_: ActivityNotFoundException) {
                    pendingUpiCallback = null
                    onResult(UpiLaunchResult.NoUpiApp)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be called before super.onCreate(); shows the system splash (Theme.App.Starting).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalUpiLauncher provides upiLauncher) {
                App()
            }
        }
        FileKit.init(this)
    }
}

@Preview
@Composable
fun AppPreview() {
    App()
}
