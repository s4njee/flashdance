package dev.flashdance.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import dev.flashdance.ui.app.FlashdanceApp

class MainActivity : ComponentActivity() {
    private val app get() = application as FlashdanceApplication

    private val permission = registerForActivityResult(RequestPermission()) { app.reminders.answered(it) }
    private val ask: (String) -> Unit = { permission.launch(it) }

    private val opening = registerForActivityResult(StartActivityForResult()) { app.files.chosen(it.data) }
    private val saving = registerForActivityResult(StartActivityForResult()) { app.files.placed(it.data) }
    private val show: (Intent, Boolean) -> Unit = { intent, isToSave ->
        (if (isToSave) saving else opening).launch(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        super.onCreate(savedInstanceState)
        app.reminders.asker = ask
        app.files.shower = show
        // One made again, or opened from the list of recent apps, still has the intent it first came with.
        val again = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !again) follow(intent)
        val graph = app.graph
        setContent { FlashdanceApp(graph) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        when (intent.action) {
            STUDY -> app.graph.studyAll()
            Intent.ACTION_VIEW -> intent.data?.let { app.files.receive(it) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.isOnScreen = true
        app.reminders.clear()
    }

    override fun onStop() {
        app.isOnScreen = false
        super.onStop()
    }

    override fun onDestroy() {
        if (app.reminders.asker === ask) app.reminders.asker = null
        if (app.files.shower === show) app.files.shower = null
        super.onDestroy()
    }

    companion object {
        /** From the reminder: to study everything that is due. */
        const val STUDY = "dev.flashdance.STUDY"
    }
}
