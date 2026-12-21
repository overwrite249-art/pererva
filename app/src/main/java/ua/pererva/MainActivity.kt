package ua.pererva

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ua.pererva.data.TimetableStore
import ua.pererva.ui.PerervaApp
import ua.pererva.ui.theme.PerervaTheme
import ua.pererva.widget.SchoolWidgetProvider

class MainActivity : ComponentActivity() {

    private var incomingPdf by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Always dark: light status/nav bar icons on the dark background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        TimetableStore.load(this)
        if (savedInstanceState == null) incomingPdf = pdfFrom(intent)
        setContent {
            PerervaTheme {
                PerervaApp(incomingPdf = incomingPdf, onIncomingHandled = { incomingPdf = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pdfFrom(intent)?.let { incomingPdf = it }
    }

    override fun onResume() {
        super.onResume()
        SchoolWidgetProvider.updateAll(this)
    }

    private fun pdfFrom(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> null
    }
}
