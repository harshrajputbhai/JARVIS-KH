package com.jarvis.kh

import android.graphics.Color
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.jarvis.kh.ui.JarvisKhApp
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val crashFile = File(filesDir, "last_crash.txt")
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try {
                crashFile.writeText(throwable.stackTraceToString())
            } catch (_: Exception) {}
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        super.onCreate(savedInstanceState)

        if (crashFile.exists()) {
            val trace = crashFile.readText()
            crashFile.delete()
            val tv = TextView(this).apply {
                text = "J.A.R.V.I.S. KH CRASH DIAGNOSTIC:\n\n$trace"
                setTextColor(Color.parseColor("#FF5252"))
                textSize = 11f
                setPadding(32, 64, 32, 32)
                setBackgroundColor(Color.parseColor("#050912"))
            }
            setContentView(ScrollView(this).apply { addView(tv) })
            return
        }

        setContent {
            JarvisKhApp()
        }
    }
}
