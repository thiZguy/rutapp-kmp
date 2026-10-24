package dev.santiago.rutapp

import androidx.compose.ui.window.ComposeUIViewController
import dev.santiago.rutapp.di.initKoin
import dev.santiago.rutapp.ui.App

/** Se llama una vez desde Swift (ContentView). */
fun MainViewController() = ComposeUIViewController(configure = { initKoin() }) { App() }
