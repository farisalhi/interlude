package com.farisalhi.interlude

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/**
 * Copies [word] to the clipboard. Android 13+ confirms a copy itself (its
 * clipboard preview), so only older versions get a toast.
 */
internal fun copyWord(context: Context, word: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(word, word))
    if (Build.VERSION.SDK_INT < 33) {
        Toast.makeText(context, "Copied “$word”", Toast.LENGTH_SHORT).show()
    }
}

/** True while the phone has a working internet connection; updates as it changes. */
@Composable
internal fun rememberOnline(): Boolean {
    val context = LocalContext.current
    val connectivity = remember { context.getSystemService(ConnectivityManager::class.java) }
    fun check(): Boolean = connectivity?.activeNetwork?.let { network ->
        connectivity.getNetworkCapabilities(network)?.let {
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    } == true
    var online by remember { mutableStateOf(check()) }
    DisposableEffect(connectivity) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = check() }
            override fun onLost(network: Network) { online = check() }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { online = check() }
        }
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        runCatching { connectivity?.registerNetworkCallback(request, callback) }
        onDispose { runCatching { connectivity?.unregisterNetworkCallback(callback) } }
    }
    return online
}

/**
 * Searches the web for [word] in the phone's default browser. The one thing in
 * the app that goes online, so it only shows while there's a connection.
 */
@Composable
internal fun WebSearchButton(word: String, modifier: Modifier = Modifier) {
    if (!rememberOnline()) return
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    IconButton(
        onClick = {
            haptics(Haptic.Tick)
            val url = Uri.Builder().scheme("https").authority("www.google.com").path("search")
                .appendQueryParameter("q", word).build()
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE))
            }
        },
        modifier = modifier
    ) {
        Icon(Icons.Rounded.TravelExplore, contentDescription = "Search the web for “$word”")
    }
}
