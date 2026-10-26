package dev.santiago.rutapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.santiago.rutapp.auth.MsalAuthService
import dev.santiago.rutapp.ui.App
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val msal: MsalAuthService by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        msal.attach(this) // MSAL abre el login de Microsoft desde esta Activity
        setContent { App() }
    }

    override fun onDestroy() {
        msal.detach(this)
        super.onDestroy()
    }
}
