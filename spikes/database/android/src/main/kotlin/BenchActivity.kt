package dev.recto.spike.database

import android.app.Activity
import android.os.Bundle
import android.util.Log
import dev.recto.data.CollectionFiles
import dev.recto.data.DataFolder
import dev.recto.data.DataPlatform
import dev.recto.data.android
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread

/** `am start -n dev.recto.spike.database/.BenchActivity --es do bench|answer|check`; results go to logcat. */
class BenchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent.getStringExtra("do")
        val files = CollectionFiles(DataPlatform.android(this), DataFolder.android(this))
        thread {
            runBlocking {
                when (action) {
                    "bench" -> bench(files, ::log)
                    "answer" -> answerForever(files) { log("committed $it") }
                    "check" -> log("check ${check(files)}")
                }
                log("done")
            }
        }
    }

    private fun log(line: String) {
        Log.i("RectoBench", line)
    }
}
