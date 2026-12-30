package io.github.abusaeedbd.library

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: LibraryVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        super.onCreate(savedInstanceState)
        scheduleReminders(applicationContext)
        if (savedInstanceState == null) follow(intent)
        setContent { App(vm) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }

    private fun follow(intent: Intent?) {
        val link = intent?.dataString ?: return
        if ('?' in link) vm.follow(link)
    }
}
