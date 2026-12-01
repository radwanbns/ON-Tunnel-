package com.ontunnel.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.TextView
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ViewGroup
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ontunnel.app.ovpn.OvpnConfigTools
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Hardcoded subscription URL – NEVER shown in the UI.
 * Content: one VLESS / VMess / Trojan link per line, or the whole file base64-encoded.
 */
// Real values are XOR-encrypted in SecureStrings.kt – never stored as plain strings.
private val SUBSCRIPTION_URL: String get() = SecureStrings.subscriptionUrl
private val TELEGRAM_URL: String get() = SecureStrings.telegramUrl

private fun openTelegram(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, TELEGRAM_URL, Toast.LENGTH_LONG).show()
    }
}

private fun openYouTube(context: Context) {
    val url = SecureStrings.youtubeUrl
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun ServerPickerDialog(
    servers: List<ServerEntry>,
    selectedId: String,
    onSelect: (ServerEntry) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).heightIn(max = 420.dp),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceC
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Server", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${servers.size}", color = Accent, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close server list")
                    }
                }
                if (servers.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("No servers available", color = TextMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(servers, key = { it.id }) { entry ->
                            Card(
                                onClick = { onSelect(entry) },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (entry.id == selectedId) SurfaceHigh else SurfaceC
                                ),
                                border = if (entry.id == selectedId) BorderStroke(1.5.dp, Accent)
                                    else BorderStroke(0.dp, Color.Transparent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (entry.id == selectedId) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (entry.id == selectedId) Accent else TextMuted
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            entry.name,
                                            color = TextMain,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(badgeFor(entry), color = TextMuted, fontSize = 11.sp)
                                    }
                                    if (entry.locked) {
                                        Icon(Icons.Default.Lock, contentDescription = "Locked", tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Approved publisher domain in the Adsterra panel (must match exactly).
private const val ADSTERRA_PUBLISHER_SITE = "https://config-download.blogspot.com/"

// Banner HTML loaded with the publisher site as baseURL (origin/referrer for Adsterra).
private const val ONTUNNEL_BANNER_HTML = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"><meta name="referrer" content="origin"><style>html,body{margin:0;padding:0;width:728px;height:90px;overflow:hidden;background:transparent}body{position:absolute;top:0;left:0;transform-origin:top left}iframe{border:0!important;display:block!important;width:728px!important;height:90px!important;max-width:none!important}</style></head><body><script>(function(){function fit(){var s=Math.min(1,window.innerWidth/728);document.body.style.transform='scale('+s+')';}fit();window.addEventListener('resize',fit);var observer=new MutationObserver(function(){document.querySelectorAll('iframe').forEach(function(frame){frame.style.setProperty('width','728px','important');frame.style.setProperty('height','90px','important');frame.style.setProperty('max-width','none','important');});});observer.observe(document.body,{childList:true,subtree:true});})();</script><script>window.atOptions={'key':'674b48e6ee7672b204df0a7bd238fd7b','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync="false" src="https://bellnewyork.org/22/674b48e6ee7672b204df0a7bd238fd7b"></script></body></html>"""

private const val ONTUNNEL_NATIVE_HTML = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"><meta name="referrer" content="origin"><style>html,body{margin:0;padding:0;width:100%;min-height:100%;overflow-x:hidden;overflow-y:auto;background:transparent}body{height:auto}#container-a616c9d9b5d3661c6ceb8d6d3c67bf0b{width:100%;min-height:280px;height:auto}</style></head><body><script async fetchpriority="high" data-cfasync="false" src="https://bellnewyork.org/21/a616c9d9b5d3661c6ceb8d6d3c67bf0b"></script><div id="container-a616c9d9b5d3661c6ceb8d6d3c67bf0b"></div></body></html>"""

private const val ONTUNNEL_SMARTLINK = "https://asiafilm.org/4/7b0958aa0beec71b026e4ee5b017f0c5"

private fun hasValidatedInternet(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    // INTERNET alone is not enough on some OEMs (captive portal / no real route).
    // VALIDATED means the system confirmed working connectivity.
    val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    return hasInternet && (validated ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
}

@Composable
private fun rememberInternetAvailable(): Boolean {
    val context = LocalContext.current
    var available by remember { mutableStateOf(hasValidatedInternet(context)) }
    LaunchedEffect(context) {
        while (true) {
            available = hasValidatedInternet(context)
            delay(2500)
        }
    }
    return available
}

@Composable
private fun AdWebView(
    modifier: Modifier,
    html: String? = null,
    url: String? = null,
    baseUrl: String = "https://bellnewyork.org/",
    openClickedLinksExternally: Boolean = false,
    injectNativeAd: Boolean = false,
    onAdVisibilityChanged: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    AndroidView(
        modifier = modifier,
        factory = {
            WebView(context).apply {
                if (injectNativeAd) visibility = android.view.View.INVISIBLE
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.databaseEnabled = true
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = android.view.View.OVER_SCROLL_NEVER
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                // Native ads need a real, network-loaded publisher origin. Loading
                // generated HTML with loadDataWithBaseURL can result in an empty
                // Native slot in Android WebView even when the same code works on Blogger.
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        super.onPageFinished(view, finishedUrl)
                        if (injectNativeAd && view != null) {
                            view.evaluateJavascript(
                                """(function() {
                                    if (!document.body) return 'no-body';
                                    document.documentElement.style.cssText =
                                        'margin:0;padding:0;width:100%;background:transparent;overflow-x:hidden;';
                                    document.body.innerHTML = '';
                                    document.body.style.cssText =
                                        'margin:0;padding:0;width:100%;min-height:280px;background:transparent;overflow-x:hidden;';
                                    var slotId = 'container-a616c9d9b5d3661c6ceb8d6d3c67bf0b';
                                    if (!document.getElementById(slotId)) {
                                        var slot = document.createElement('div');
                                        slot.id = slotId;
                                        slot.style.cssText = 'display:block;width:100%;min-height:280px;height:auto;margin:0;padding:0;';
                                        document.body.appendChild(slot);
                                    }
                                    if (!document.getElementById('ontunnel-native-ad-script')) {
                                        var script = document.createElement('script');
                                        script.id = 'ontunnel-native-ad-script';
                                        script.async = true;
                                        script.setAttribute('data-cfasync', 'false');
                                        script.src = 'https://bellnewyork.org/21/a616c9d9b5d3661c6ceb8d6d3c67bf0b';
                                        document.body.appendChild(script);
                                    }
                                    return 'native-ad-injected';
                                })();""".trimIndent()
                            ) {
                                view.visibility = android.view.View.VISIBLE
                            }
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        if (openClickedLinksExternally && request?.hasGesture() == true) {
                            return try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, request.url)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                                true
                            } catch (_: ActivityNotFoundException) {
                                false
                            }
                        }
                        return false
                    }
                }
                webChromeClient = WebChromeClient()
                if (url != null) loadUrl(url)
                else loadDataWithBaseURL(baseUrl, html.orEmpty(), "text/html", "UTF-8", null)
            }
        },
        update = { }
    )
}


@Composable
private fun HomeAdPlacements() {
    // Load the Native ad document directly with the approved publisher origin.
    // Do not first load the Blogger page and then erase its DOM: that can cancel
    // scripts, leave the WebView invisible, or prevent the Native slot rendering.
    AdWebView(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .padding(vertical = 8.dp),
        html = ONTUNNEL_NATIVE_HTML,
        baseUrl = ADSTERRA_PUBLISHER_SITE,
        openClickedLinksExternally = true
    )
}

@Composable
private fun NativeLaunchAdDialog(onDismiss: () -> Unit) {
    // Keep the launch ad open until the user explicitly taps the X button.
    BackHandler(onBack = { })
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            color = SurfaceC
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Advertisement", color = TextMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close advertisement", tint = TextMain)
                    }
                }
                AdWebView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    html = ONTUNNEL_NATIVE_HTML,
                    baseUrl = ADSTERRA_PUBLISHER_SITE,
                    openClickedLinksExternally = true
                )
            }
        }
    }
}

@Composable
private fun SmartLinkAdDialog(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            color = SurfaceC
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Advertisement", color = TextMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close advertisement", tint = TextMain)
                    }
                }
                AdWebView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    url = ONTUNNEL_SMARTLINK,
                    openClickedLinksExternally = true
                )
            }
        }
    }
}

private class EditorTarget(val entry: ServerEntry?, val profile: ServerProfile)
private class OvpnEditorTarget(val entry: ServerEntry?, val profile: OvpnProfile)
private class SshEditorTarget(val entry: ServerEntry?, val profile: SshProfile)

// ═══════════════════════════════════════════════════════════════════════
//  Root screen
// ═══════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ONTunnelApp(
    status: VpnStatus,
    statusDetail: String?,
    error: String?,
    tampered: Boolean,
    onDismissError: () -> Unit,
    onConnect: (ServerEntry) -> Unit,
    onDisconnect: () -> Unit,
    ovpnMissing: Boolean,
    onDismissOvpnMissing: () -> Unit,
    onOpenOvpnStore: () -> Unit,
    appUpdate: AppUpdateInfo?,
    onDownloadAppUpdate: (AppUpdateInfo) -> Unit,
    updateDownloading: Boolean,
    updateProgress: Int,
    onDismissAppUpdate: () -> Unit,
    incomingServerFileUri: Uri?,
    onIncomingFileHandled: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { ServerStore(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var servers by remember { mutableStateOf(store.load()) }
    var selectedId by remember { mutableStateOf(store.selectedId) }
    var isUpdating by remember { mutableStateOf(false) }
    var updateSuccessBanner by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var currentTab by rememberSaveable { mutableStateOf("HOME") }
    var showAddSheet by remember { mutableStateOf(false) }
    var showServerPicker by remember { mutableStateOf(false) }
    val internetAvailable = rememberInternetAvailable()
    var showSmartLinkAd by rememberSaveable { mutableStateOf(false) }
    var showNativeLaunchAd by rememberSaveable { mutableStateOf(true) }
    var showPaste by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EditorTarget?>(null) }
    var ovpnEditing by remember { mutableStateOf<OvpnEditorTarget?>(null) }
    var sshEditing by remember { mutableStateOf<SshEditorTarget?>(null) }
    var jsonEditing by remember { mutableStateOf<ServerEntry?>(null) }
    var passwordPurpose by remember { mutableStateOf<String?>(null) }
    var passwordInput by remember { mutableStateOf("") }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    var pendingShareEntry by remember { mutableStateOf<ServerEntry?>(null) }
    var pendingCotExportEntry by remember { mutableStateOf<ServerEntry?>(null) }
    var cotExportEntry by remember { mutableStateOf<ServerEntry?>(null) }
    var cotNoteInput by remember { mutableStateOf("") }
    var cotLockEnabled by remember { mutableStateOf(false) }
    var cotExportText by remember { mutableStateOf<String?>(null) }

    var dnsMode by remember { mutableStateOf(store.dnsMode) }
    var customDns by remember { mutableStateOf(store.customDns) }

    var themeMode by remember { mutableStateOf(store.themeMode) }
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) { "light" -> false; "dark" -> true; else -> systemDark }
    Pal.dark = dark
    SideEffect {
        (context as? Activity)?.window?.let { w ->
            val c = WindowCompat.getInsetsController(w, w.decorView)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }

    fun message(text: String) { scope.launch { snackbar.showSnackbar(message = text, duration = SnackbarDuration.Short) } }

    fun saveServers(list: List<ServerEntry>) {
        servers = list
        store.save(list)
    }

    fun select(id: String) {
        selectedId = id
        store.selectedId = id
    }

    fun selectRandom() {
        if (servers.isEmpty()) { message("No servers available"); return }
        val pick = servers.random()
        select(pick.id)
        message("Random: ${pick.name}")
    }

    fun selectAuto() {
        if (servers.isEmpty()) { message("No servers available"); return }
        // Prefer locked (subscription) servers, otherwise any
        val pool = servers.filter { it.locked }.ifEmpty { servers }
        val pick = pool.random()
        select(pick.id)
        message("Auto selected: ${pick.name}")
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label – copied", Toast.LENGTH_SHORT).show()
    }

    fun runUpdate(auto: Boolean) {
        if (isUpdating) return
        if (!isSubscriptionConfigured()) {
            if (!auto) message("Subscription URL not configured")
            return
        }
        scope.launch {
            isUpdating = true
            val result = withContext(Dispatchers.IO) { fetchAndParseSubscription(context, SUBSCRIPTION_URL) }
            isUpdating = false
            result.onSuccess { fresh ->
                // Deduplicate subscription entries by actual profile, not display name.
                // The same V2Ray URI can appear more than once with different labels.
                fun profileKey(e: ServerEntry) = "${e.type}|${e.config.trim()}"
                val uniqueFresh = fresh.distinctBy { profileKey(it) }

                val previousSubscription = servers.filter { it.subscription }
                // Older app versions saved Raw subscription entries as locked=true but
                // without the subscription marker. Match those against the downloaded
                // profiles and migrate them instead of keeping a second copy as manual.
                val legacySubscription = servers.filter { old ->
                    !old.subscription && old.locked &&
                        uniqueFresh.any { freshEntry ->
                            profileKey(freshEntry) == profileKey(old) ||
                                freshEntry.name.trim().equals(old.name.trim(), ignoreCase = true)
                        }
                }
                val oldByProfile = (previousSubscription + legacySubscription)
                    .associateBy { profileKey(it) }

                val newLocked = uniqueFresh.map { e ->
                    (oldByProfile[profileKey(e)]?.let { e.copy(id = it.id) } ?: e)
                        .copy(locked = true, subscription = true)
                }
                val oldSubscription = previousSubscription + legacySubscription
                val previousKeys = oldSubscription.map { profileKey(it) }.toSet()
                val oldByName = oldSubscription.groupBy { it.name.trim().lowercase() }
                val added = newLocked.count { freshEntry ->
                    profileKey(freshEntry) !in previousKeys &&
                        oldByName[freshEntry.name.trim().lowercase()].isNullOrEmpty()
                }
                val updated = newLocked.count { freshEntry ->
                    val sameProfile = oldByProfile[profileKey(freshEntry)]
                    val sameName = !oldByName[freshEntry.name.trim().lowercase()].isNullOrEmpty()
                    (sameProfile != null && sameProfile.name != freshEntry.name) ||
                        (profileKey(freshEntry) !in previousKeys && sameName)
                }
                val newKeys = newLocked.map { profileKey(it) }.toSet()
                val removed = oldSubscription.count { profileKey(it) !in newKeys }
                val manual = servers.filter { !it.subscription && it !in legacySubscription }
                val merged = newLocked + manual
                // Apply subscription changes immediately for both automatic and manual checks.
                // Keep the currently selected server whenever its ID still exists.
                saveServers(merged)
                if (merged.none { it.id == selectedId }) {
                    select(merged.firstOrNull()?.id.orEmpty())
                }
                val changed = added + updated + removed
                if (changed > 0) {
                    // Show success only when the subscription actually adds, changes,
                    // or removes at least one server. This also covers background refreshes
                    // while the app UI is currently visible.
                    updateSuccessBanner = true
                } else if (!auto) {
                    // Preserve a normal status message when the downloaded list is unchanged.
                    message("Update Success")
                    message("Servers are already up to date")
                }
            }.onFailure { e ->
                if (!auto) message("Update failed: ${e.message}")
            }
        }
    }

    fun addParsed(parsed: V2RayConfigParser.Parsed): ServerEntry {
        val entry = ServerEntry(name = parsed.name, config = parsed.config, uri = parsed.uri)
        saveServers(servers + entry)
        select(entry.id)
        return entry
    }

    fun openOvpnEditorFromText(text: String, suggestedName: String? = null) {
        try {
            ovpnEditing = OvpnEditorTarget(null, OvpnProfile.fromOvpnText(text, suggestedName))
        } catch (e: Exception) {
            message(e.message ?: "Invalid .ovpn file")
        }
    }

    fun addImported(imported: List<ServerEntry>) {
        // Locally imported locked servers are still user-owned and deletable.
        // Only built-in subscription entries are excluded from duplicate checks.
        val localServers = servers.filter { !it.subscription }
        val fresh = imported.filterNot { candidate ->
            localServers.any { it.type == candidate.type && it.config == candidate.config }
        }
        if (fresh.isEmpty()) { message("These servers are already imported"); return }
        saveServers(servers + fresh)
        select(fresh.first().id)
        message("Imported ${fresh.size} server(s)")
    }

    fun beginCotImport(text: String) {
        if (ServerTransfer.requiresPasswordCot(text)) {
            pendingImportText = text
            passwordInput = ""
            passwordPurpose = "import_cot"
            return
        }
        try { addImported(listOf(ServerTransfer.importCot(text))) }
        catch (e: Exception) { message(e.message ?: "Could not import .cot server") }
    }

    fun shareServerUri(entry: ServerEntry, locked: Boolean) {
        try {
            val uri = ServerTransfer.shareUri(entry, locked)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("URI", uri))
            Toast.makeText(context, if (locked) "Encrypted locked URI copied" else "Copied to clipboard", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { message(e.message ?: "This server cannot be copied as URI") }
    }

    fun shareServerJson(entry: ServerEntry) {
        try { val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; cm.setPrimaryClip(ClipData.newPlainText("JSON", ServerTransfer.export(listOf(entry)))); Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show() }
        catch (e: Exception) { message(e.message ?: "Could not copy JSON") }
    }

    fun importFromClipboard() {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
            if (text.isBlank()) {
                message("Clipboard is empty")
                return
            }
            when {
                ServerTransfer.isCotFile(text) -> {
                    beginCotImport(text)
                }
                OvpnConfigTools.looksLikeOvpn(text) -> {
                    openOvpnEditorFromText(text)
                }
                ServerTransfer.isLockedUri(text) -> {
                    if (ServerTransfer.requiresPasswordUri(text)) {
                        pendingImportText = text
                        passwordInput = ""
                        passwordPurpose = "import_uri"
                    } else addImported(ServerTransfer.importText(text))
                }
                ServerTransfer.isLockedFile(text) -> {
                    if (ServerTransfer.requiresPassword(text)) {
                        pendingImportText = text
                        passwordInput = ""
                        passwordPurpose = "import_file"
                    } else addImported(ServerTransfer.importServers(text, preserveLock = true))
                }
                else -> {
                    val imported = ServerTransfer.importText(text)
                    if (imported.isEmpty()) {
                        message("No supported servers found in clipboard")
                    } else {
                        addImported(imported)
                    }
                }
            }
        } catch (e: Exception) {
            message(e.message?.takeIf { it.isNotBlank() } ?: "No supported servers found in clipboard")
        }
    }

    LaunchedEffect(incomingServerFileUri) {
        val uri = incomingServerFileUri
        if (uri != null) {
            try {
                val text = if (uri.scheme.equals("ontunnel", ignoreCase = true)) {
                    uri.toString()
                } else {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read file")
                    if (bytes.size > 5_000_000) error("Server file is too large")
                    String(bytes, Charsets.UTF_8)
                }
                if (ServerTransfer.isCotFile(text)) {
                    beginCotImport(text)
                } else if (OvpnConfigTools.looksLikeOvpn(text)) {
                    openOvpnEditorFromText(text, displayName(context, uri)?.substringBeforeLast('.'))
                } else if (ServerTransfer.isLockedUri(text)) {
                    if (ServerTransfer.requiresPasswordUri(text)) {
                        pendingImportText = text
                        passwordInput = ""
                        passwordPurpose = "import_uri"
                    } else addImported(ServerTransfer.importText(text))
                } else if (ServerTransfer.isLockedFile(text)) {
                    if (ServerTransfer.requiresPassword(text)) {
                        pendingImportText = text
                        passwordInput = ""
                        passwordPurpose = "import_file"
                    } else addImported(ServerTransfer.importServers(text, preserveLock = true))
                } else addImported(ServerTransfer.importText(text))
            } catch (e: Exception) { message(e.message ?: "Could not open server file") }
            finally { onIncomingFileHandled() }
        }
    }

    val ovpnFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the file")
                if (bytes.size > 1_000_000) error("File is too large")
                val name = displayName(context, uri)?.substringBeforeLast('.')
                openOvpnEditorFromText(String(bytes, Charsets.UTF_8), name)
            } catch (e: Exception) {
                message(e.message ?: "Could not import the file")
            }
        }
    }

    val serverFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read file")
            if (bytes.size > 5_000_000) error("Server file is too large")
            val text = String(bytes, Charsets.UTF_8)
            if (ServerTransfer.isCotFile(text)) {
                beginCotImport(text)
            } else if (OvpnConfigTools.looksLikeOvpn(text)) {
                openOvpnEditorFromText(text, displayName(context, uri)?.substringBeforeLast('.'))
            } else if (ServerTransfer.isLockedUri(text)) {
                if (ServerTransfer.requiresPasswordUri(text)) {
                    pendingImportText = text
                    passwordInput = ""
                    passwordPurpose = "import_uri"
                } else addImported(ServerTransfer.importText(text))
            } else if (ServerTransfer.isLockedFile(text)) {
                if (ServerTransfer.requiresPassword(text)) {
                    pendingImportText = text
                    passwordInput = ""
                    passwordPurpose = "import_file"
                } else addImported(ServerTransfer.importServers(text, preserveLock = true))
            } else addImported(ServerTransfer.importText(text))
        } catch (e: Exception) { message(e.message ?: "Could not import server file") }
    }
    val cotExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.ontunnel.ot")) { uri: Uri? ->
        if (uri != null) try {
            val data = cotExportText ?: error("Nothing to export")
            context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray(Charsets.UTF_8)) } ?: error("Cannot create file")
            message("ON Tunnel server file exported")
        } catch (e: Exception) { message(e.message ?: "Export failed") }
        cotExportText = null
    }
    fun openEditor(e: ServerEntry) {
        if (e.isSsh) {
            val profile = SshProfile.fromJson(e.config)
            if (profile != null) sshEditing = SshEditorTarget(e, profile) else message("Invalid SSH profile")
            return
        }
        if (e.isOpenVpn) {
            val profile = OvpnProfile.fromJson(e.config)
            if (profile != null) ovpnEditing = OvpnEditorTarget(e, profile) else message("Invalid OpenVPN profile")
            return
        }
        val profile = try { if (e.uri.isNotBlank()) V2RayConfigParser.parseUri(e.uri) else null } catch (_: Exception) { null }
        if (profile != null) editing = EditorTarget(e, profile) else jsonEditing = e
    }

    fun toggleConnect() {
        if (tampered) { message("App integrity check failed – connection disabled"); return }
        if (status == VpnStatus.Connected || (status == VpnStatus.Connecting && statusDetail != null)) { onDisconnect(); return }
        val sel = servers.firstOrNull { it.id == selectedId }
        if (sel == null) message("Please select a server first") else onConnect(sel)
    }

    // Show the connection SmartLink at most once every 30 minutes,
    // even when the user disconnects or switches servers repeatedly.
    LaunchedEffect(status) {
        if (status == VpnStatus.Connected && !showSmartLinkAd) {
            val adPrefs = context.getSharedPreferences("ontunnel_ad_limits", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastShown = adPrefs.getLong("smartlink_last_shown", 0L)
            val cooldownMs = 1L * 60L * 1000L
            if (now - lastShown >= cooldownMs) {
                adPrefs.edit().putLong("smartlink_last_shown", now).apply()
                showSmartLinkAd = true
            }
        }
    }

    LaunchedEffect(Unit) {
        runUpdate(auto = true)
    }

    MaterialTheme(colorScheme = appColorScheme(dark), shapes = AppShapes) {
        Surface(
            color = Bg,
            modifier = Modifier.fillMaxSize().pointerInput(currentTab) {
                var horizontalDrag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        horizontalDrag += dragAmount
                    },
                    onDragEnd = {
                        // Swipe between the three main pages: HOME → SERVERS → LOGS.
                        // Swipe left moves back through the same pages.
                        if (horizontalDrag > 60f) {
                            currentTab = when (currentTab) {
                                "HOME" -> "SERVERS"
                                "SERVERS" -> "LOGS"
                                else -> "LOGS"
                            }
                        } else if (horizontalDrag < -60f) {
                            currentTab = when (currentTab) {
                                "LOGS" -> "SERVERS"
                                "SERVERS" -> "HOME"
                                else -> "HOME"
                            }
                        }
                        horizontalDrag = 0f
                    },
                    onDragCancel = { horizontalDrag = 0f }
                )
            }
        ) {
            val v2Target = editing
            val ovTarget = ovpnEditing
            val sshTarget = sshEditing
            if (sshTarget != null) {
                BackHandler { sshEditing = null }
                SshEditorScreen(
                    title = if (sshTarget.entry == null) "New SSH server" else "Edit SSH server",
                    initial = sshTarget.profile,
                    onBack = { sshEditing = null },
                    onSave = { profile ->
                        val old = sshTarget.entry
                        if (old == null) {
                            val entry = ServerEntry.ssh(profile)
                            saveServers(servers + entry)
                            select(entry.id)
                        } else {
                            val updated = old.copy(name = profile.name, config = profile.toJson().toString())
                            saveServers(servers.map { if (it.id == old.id) updated else it })
                        }
                        sshEditing = null
                        Toast.makeText(context, "Server saved", Toast.LENGTH_SHORT).show()
                    }
                )
            } else if (ovTarget != null) {
                BackHandler { ovpnEditing = null }
                OvpnEditorScreen(
                    title = if (ovTarget.entry == null) "New OpenVPN server" else "Edit OpenVPN server",
                    initial = ovTarget.profile,
                    onBack = { ovpnEditing = null },
                    onSave = { profile ->
                        val old = ovTarget.entry
                        if (old == null) {
                            val entry = ServerEntry.openVpn(profile)
                            saveServers(servers + entry)
                            select(entry.id)
                        } else {
                            val updated = old.copy(name = profile.name, config = profile.toJson().toString())
                            saveServers(servers.map { if (it.id == old.id) updated else it })
                        }
                        ovpnEditing = null
                        Toast.makeText(context, "Server saved", Toast.LENGTH_SHORT).show()
                    }
                )
            } else if (v2Target != null) {
                BackHandler { editing = null }
                ServerEditorScreen(
                    title = if (v2Target.entry == null) "New server" else "Edit server",
                    initial = v2Target.profile,
                    onBack = { editing = null },
                    onSave = { profile ->
                        val parsed = V2RayConfigParser.fromProfile(profile)
                        val old = v2Target.entry
                        if (old == null) {
                            addParsed(parsed)
                        } else {
                            val updated = old.copy(name = parsed.name, config = parsed.config, uri = parsed.uri)
                            saveServers(servers.map { if (it.id == old.id) updated else it })
                        }
                        editing = null
                        Toast.makeText(context, "Server saved", Toast.LENGTH_SHORT).show()
                    }
                )
            } else if (currentTab == "LOGS") {
                BackHandler { currentTab = "HOME" }
                LogsScreen(onBack = { currentTab = "HOME" }, onConfig = { currentTab = "HOME" }, onMore = { currentTab = "MORE" })
            } else if (currentTab == "MORE") {
                BackHandler { currentTab = "HOME" }
                MoreScreen(
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        store.themeMode = it
                    },
                    onHome = { currentTab = "HOME" },
                    onServers = { currentTab = "HOME" },
                    onLogs = { currentTab = "LOGS" }
                )
            } else {
                val selected = servers.firstOrNull { it.id == selectedId }

                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Accent.copy(alpha = if (dark) 0.16f else 0.12f),
                            0.55f to Bg,
                            1f to Bg
                        )
                    )
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbar,
                                modifier = Modifier.fillMaxWidth()
                            ) { data ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = SurfaceC,
                                    contentColor = TextMain,
                                    border = BorderStroke(1.dp, Accent.copy(alpha = 0.22f)),
                                    shadowElevation = 5.dp
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = Accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = data.visuals.message,
                                            color = TextMain,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 20.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        },
                        bottomBar = {
                            Column {
                                Box(
                                    Modifier.fillMaxWidth().height(50.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AdWebView(
                                        modifier = Modifier.fillMaxWidth().height(50.dp),
                                        html = ONTUNNEL_BANNER_HTML,
                                        baseUrl = ADSTERRA_PUBLISHER_SITE,
                                        openClickedLinksExternally = true
                                    )
                                }
                                HomeConfigLogsBottomBar(
                                    selectedTab = "HOME",
                                    onHome = { currentTab = "HOME" },
                                    onConfig = { currentTab = "HOME" },
                                    onLogs = { currentTab = "LOGS" }
                                )
                            }
                        },
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text("ON Tunnel", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                                },
                                actions = {
                                    if (currentTab == "HOME") {
                                        IconButton(onClick = { currentTab = "MORE" }) {
                                            Icon(Icons.Default.Settings, contentDescription = "More settings")
                                        }
                                    }
                                },
                                navigationIcon = {
                                    if (currentTab == "HOME") Box {
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Default.Menu, "Menu")
                                        }
                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                            DropdownMenuItem(
                                                text = { Text(if (isUpdating) "Checking..." else "Check update") },
                                                leadingIcon = {
                                                    if (isUpdating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                                    else Icon(Icons.Default.Refresh, null)
                                                },
                                                enabled = !isUpdating,
                                                onClick = { menuOpen = false; runUpdate(auto = false) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Add server") },
                                                leadingIcon = { Icon(Icons.Default.Add, null) },
                                                onClick = { menuOpen = false; showAddSheet = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Paste link / JSON") },
                                                leadingIcon = { Icon(Icons.Default.Edit, null) },
                                                onClick = { menuOpen = false; showPaste = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Import from clipboard") },
                                                leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                                                onClick = { menuOpen = false; importFromClipboard() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Import server file") },
                                                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                                onClick = { menuOpen = false; serverFilePicker.launch(arrayOf("*/*")) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Export a server (.ot)") },
                                                leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                                                enabled = servers.any { !it.locked && !it.subscription },
                                                onClick = {
                                                    menuOpen = false
                                                    message("Open a server's three-dot menu and choose Export server (.ot)")
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Telegram channel") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, null) },
                                                onClick = { menuOpen = false; openTelegram(context) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("YouTube channel") },
                                                leadingIcon = { Icon(Icons.Default.PlayCircle, null) },
                                                onClick = { menuOpen = false; openYouTube(context) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete added servers") },
                                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = RedErr) },
                                                onClick = { menuOpen = false; confirmDeleteAll = true }
                                            )
                                        }
                                    }
                                },
                                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                    containerColor = Color.Transparent,
                                    titleContentColor = TextMain,
                                    navigationIconContentColor = TextMain,
                                    actionIconContentColor = TextMain
                                )
                            )
                        }
                    ) { padding ->
                        HomeServersScreen(
                            padding = padding,
                            status = status,
                            detail = statusDetail,
                            error = error,
                            tampered = tampered,
                            onDismissError = onDismissError,
                            selected = selected,
                            servers = servers,
                            selectedId = selectedId,
                            isUpdating = isUpdating,
                            onToggleConnect = ::toggleConnect,
                            onSelectServer = { entry ->
                                if (tampered) {
                                    message("App integrity check failed – connection disabled")
                                } else {
                                    val sameServer = selectedId == entry.id
                                    select(entry.id)
                                    when (status) {
                                        VpnStatus.Disconnected -> onConnect(entry)
                                        VpnStatus.Connected -> {
                                            if (!sameServer) {
                                                scope.launch {
                                                    onDisconnect()
                                                    delay(700)
                                                    onConnect(entry)
                                                }
                                            }
                                        }
                                        VpnStatus.Connecting -> {
                                            if (!sameServer) {
                                                scope.launch {
                                                    onDisconnect()
                                                    delay(700)
                                                    onConnect(entry)
                                                }
                                            }
                                        }
                                        VpnStatus.Disconnecting -> message("Please wait for disconnection to finish")
                                    }
                                }
                            },
                            onEdit = ::openEditor,
                            onShareUri = ::shareServerUri,
                            onShareJson = ::shareServerJson,
                            onExportCot = { entry -> cotExportEntry = entry; cotNoteInput = ""; cotLockEnabled = false },
                            onDuplicate = { entry ->
                                val duplicate = entry.copy(id = java.util.UUID.randomUUID().toString(), name = entry.name + " (Copy)")
                                saveServers(servers + duplicate)
                                select(duplicate.id)
                                message("Server duplicated")
                            },
                            onDelete = { entry ->
                                saveServers(servers.filterNot { it.id == entry.id })
                                if (selectedId == entry.id) select(servers.firstOrNull { it.id != entry.id }?.id.orEmpty())
                                message("Server deleted")
                            },
                            onAuto = ::selectAuto,
                            onRandom = ::selectRandom,
                            onRefresh = { runUpdate(auto = false) },
                            onAdd = { showAddSheet = true },
                            serverManagementOnly = true
                        )
                    }
                }


            } // end else (no editor)

            if (showNativeLaunchAd && internetAvailable) {
                NativeLaunchAdDialog(onDismiss = { showNativeLaunchAd = false })
            }

            if (internetAvailable && showSmartLinkAd) {
                SmartLinkAdDialog(onDismiss = { showSmartLinkAd = false })
            }

            // ── Add-server sheet ───────────────────────────────────────
            if (showAddSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showAddSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = SurfaceC
                ) {
                    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                        Text("Add server", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                        SheetRow(Icons.Default.FolderOpen, "Import OpenVPN file", "Pick an .ovpn profile from your device") {
                            showAddSheet = false
                            ovpnFilePicker.launch(arrayOf("*/*"))
                        }
                        SheetRow(Icons.Default.VpnKey, "New OpenVPN profile", "Paste a config and set payload / WebSocket") {
                            showAddSheet = false
                            ovpnEditing = OvpnEditorTarget(null, OvpnProfile())
                        }
                        SheetRow(Icons.Default.Terminal, "New SSH server", "Direct, proxy, payload, TLS and more") {
                            showAddSheet = false
                            sshEditing = SshEditorTarget(null, SshProfile())
                        }
                        SheetRow(Icons.Default.Edit, "Paste link / config", "VLESS, VMess, Trojan, JSON or .ovpn text") {
                            showAddSheet = false
                            showPaste = true
                        }
                        SheetRow(Icons.Default.ContentPaste, "Import from clipboard", "Add everything copied to the clipboard") {
                            showAddSheet = false
                            importFromClipboard()
                        }
                        SheetRow(Icons.Default.Add, "Add V2Ray server manually", "Full editor: transport, TLS, Reality…") {
                            showAddSheet = false
                            editing = EditorTarget(null, ServerProfile())
                        }
                    }
                }
            }

            if (updateDownloading) {
                AlertDialog(
                    onDismissRequest = { },
                    containerColor = SurfaceC,
                    title = { Text("Downloading ON Tunnel", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            LinearProgressIndicator(progress = { updateProgress / 100f }, modifier = Modifier.fillMaxWidth())
                            Text("$updateProgress%", color = TextMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                            Text("Please keep the app open until the download finishes.", color = TextMuted)
                        }
                    },
                    confirmButton = {}
                )
            }

            appUpdate?.takeIf { !updateDownloading }?.let { update ->
                AlertDialog(
                    onDismissRequest = onDismissAppUpdate,
                    containerColor = SurfaceC,
                    title = { Text("ON Tunnel update available", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("Version ${update.versionName} is available. Download and install it now?", color = TextMuted)
                    },
                    confirmButton = {
                        Button(onClick = { onDownloadAppUpdate(update) }) { Text("Download and install") }
                    },
                    dismissButton = { TextButton(onClick = onDismissAppUpdate) { Text("Later") } }
                )
            }

            if (ovpnMissing) {
                AlertDialog(
                    onDismissRequest = onDismissOvpnMissing,
                    containerColor = SurfaceC,
                    icon = { Icon(Icons.Default.VpnKey, null, tint = Accent, modifier = Modifier.size(30.dp)) },
                    title = { Text("OpenVPN for Android required", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
                    text = {
                        Text(
                            "OpenVPN connections run on the free “OpenVPN for Android” app (package de.blinkt.openvpn). " +
                                "Install it from Google Play or F-Droid, then connect again. ON Tunnel handles the profile, payload and WebSocket transport.",
                            color = TextMuted
                        )
                    },
                    confirmButton = { Button(onClick = onOpenOvpnStore) { Text("Open Google Play") } },
                    dismissButton = { TextButton(onClick = onDismissOvpnMissing) { Text("Later") } }
                )
            }

            // ── Dialogs ────────────────────────────────────────────────
            if (showServerPicker) {
                ServerPickerDialog(
                    servers = servers,
                    selectedId = selectedId,
                    onDismiss = { showServerPicker = false },
                    onSelect = { entry ->
                        if (entry.id != selectedId &&
                            (status == VpnStatus.Connected || status == VpnStatus.Connecting)
                        ) {
                            onDisconnect()
                        }
                        select(entry.id)
                        showServerPicker = false
                        message("Selected: ${entry.name}")
                    }
                )
            }

            if (showPaste) {
                PasteDialog(
                    title = "Add server",
                    initial = "",
                    confirmText = "Add",
                    onDismiss = { showPaste = false },
                    onConfirm = { text ->
                        if (OvpnConfigTools.looksLikeOvpn(text)) {
                            showPaste = false
                            openOvpnEditorFromText(text)
                        } else if (ServerTransfer.isCotFile(text)) {
                            try {
                                beginCotImport(text)
                                showPaste = false
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "Invalid .ot file", Toast.LENGTH_LONG).show()
                            }
                        } else if (ServerTransfer.isLockedUri(text)) {
                            if (ServerTransfer.requiresPasswordUri(text)) {
                                pendingImportText = text
                                passwordInput = ""
                                passwordPurpose = "import_uri"
                            } else addImported(ServerTransfer.importText(text))
                            showPaste = false
                        } else if (ServerTransfer.isLockedFile(text)) {
                            if (ServerTransfer.requiresPassword(text)) {
                                pendingImportText = text
                                passwordInput = ""
                                passwordPurpose = "import_file"
                            } else addImported(ServerTransfer.importServers(text, preserveLock = true))
                            showPaste = false
                        } else {
                            try {
                                addImported(ServerTransfer.importText(text))
                                showPaste = false
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "Invalid configuration", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }

            jsonEditing?.let { entry ->
                PasteDialog(
                    title = "Edit JSON",
                    initial = entry.config,
                    confirmText = "Save",
                    onDismiss = { jsonEditing = null },
                    onConfirm = { text ->
                        try {
                            val parsed = V2RayConfigParser.parse(text)
                            val updated = entry.copy(name = parsed.name, config = parsed.config, uri = parsed.uri)
                            saveServers(servers.map { if (it.id == entry.id) updated else it })
                            jsonEditing = null
                            Toast.makeText(context, "Server saved", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Invalid configuration", Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }

            if (cotExportEntry != null) {
                AlertDialog(
                    onDismissRequest = { cotExportEntry = null },
                    containerColor = SurfaceC,
                    title = { Text("Export server as .ot", color = TextMain, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Add an optional HTML note. It will appear with this server after import. Links in the note can be opened.",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = cotNoteInput,
                                onValueChange = { cotNoteInput = it },
                                label = { Text("HTML note") },
                                placeholder = { Text(SecureStrings.exampleNoteHtml) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 220.dp)
                            )
                            Text("File protection", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (cotLockEnabled) {
                                    OutlinedButton(onClick = { cotLockEnabled = false }, modifier = Modifier.weight(1f)) {
                                        Text("Unlocked")
                                    }
                                    Button(onClick = { cotLockEnabled = true }, modifier = Modifier.weight(1f)) {
                                        Text("Locked")
                                    }
                                } else {
                                    Button(onClick = { cotLockEnabled = false }, modifier = Modifier.weight(1f)) {
                                        Text("Unlocked")
                                    }
                                    OutlinedButton(onClick = { cotLockEnabled = true }, modifier = Modifier.weight(1f)) {
                                        Text("Locked")
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            try {
                                val entry = cotExportEntry ?: error("No server selected")
                                cotExportText = ServerTransfer.exportCot(entry, cotNoteInput, cotLockEnabled)
                                val safeName = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                    .trim('_').ifBlank { "ON-Tunnel-server" }
                                cotExportPicker.launch("$safeName.ot")
                                cotExportEntry = null
                            } catch (e: Exception) {
                                message(e.message ?: "Export failed")
                            }
                        }) { Text("Export .ot", color = Accent) }
                    },
                    dismissButton = {
                        TextButton(onClick = { cotExportEntry = null }) { Text("Cancel", color = TextMuted) }
                    }
                )
            }

            if (passwordPurpose != null) {
                AlertDialog(
                    onDismissRequest = {
                        passwordPurpose = null
                        pendingImportText = null
                        pendingShareEntry = null
                        pendingCotExportEntry = null
                        passwordInput = ""
                    },
                    containerColor = SurfaceC,
                    title = {
                        Text(
                            when (passwordPurpose) {
                                "export_uri" -> "Set password for locked URI"
                                "export_cot" -> "Set password for locked .ot"
                                else -> "Unlock server"
                            },
                            color = TextMain
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (passwordPurpose == "export_uri" || passwordPurpose == "export_cot")
                                    "Choose a password with at least 6 characters. Share it separately with the recipient."
                                else "Enter the password chosen by the server owner.",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            try {
                                when (passwordPurpose) {
                                    "export_uri" -> {
                                        val entry = pendingShareEntry ?: error("No server selected")
                                        val encryptedUri = ServerTransfer.shareUri(entry, true, passwordInput)
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("URI", encryptedUri))
                                        Toast.makeText(context, "Encrypted locked URI copied", Toast.LENGTH_SHORT).show()
                                        pendingShareEntry = null
                                    }
                                    "export_cot" -> {
                                        val entry = pendingCotExportEntry ?: error("No server selected")
                                        cotExportText = ServerTransfer.exportCot(entry, cotNoteInput, true, passwordInput)
                                        val safeName = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                            .trim('_').ifBlank { "ON-Tunnel-server" }
                                        cotExportPicker.launch("$safeName.cot")
                                        pendingCotExportEntry = null
                                    }
                                    else -> {
                                        val pending = pendingImportText ?: error("Missing file")
                                        val imported = when (passwordPurpose) {
                                            "import_uri" -> ServerTransfer.importText(pending, passwordInput)
                                            "import_cot" -> listOf(ServerTransfer.importCot(pending, passwordInput))
                                            else -> ServerTransfer.importServers(pending, passwordInput, preserveLock = true)
                                        }
                                        addImported(imported)
                                        pendingImportText = null
                                    }
                                }
                                passwordPurpose = null
                                passwordInput = ""
                            } catch (e: Exception) { message(e.message ?: "Transfer failed") }
                        }) {
                            Text(
                                if (passwordPurpose == "export_uri" || passwordPurpose == "export_cot")
                                    "Encrypt and continue" else "Unlock and import",
                                color = Accent
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            passwordPurpose = null
                            pendingImportText = null
                        }) { Text("Cancel", color = TextMuted) }
                    }
                )
            }


            // Xray Tunnel-style success banner: bottom-center, not a dialog.
            if (currentTab == "HOME" && updateSuccessBanner) {
                LaunchedEffect(updateSuccessBanner) {
                    delay(2500L)
                    updateSuccessBanner = false
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .padding(bottom = 14.dp)
                            .height(54.dp),
                        shape = RoundedCornerShape(17.dp),
                        color = GreenOk,
                        shadowElevation = 4.dp,
                        contentColor = Color.White
                    ) {
                        Row(
                            Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                "Update Success",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
            }

            if (confirmDeleteAll) {
                AlertDialog(
                    onDismissRequest = { confirmDeleteAll = false },
                    containerColor = SurfaceC,
                    title = { Text("Delete added servers?") },
                    text = { Text("This removes only the servers you added (from clipboard, links, files or manually). Locked subscription servers are kept.", color = TextMuted) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDeleteAll = false
                            val keep = servers.filter { it.subscription }
                            saveServers(keep)
                            if (keep.none { it.id == selectedId }) select("")
                        }) { Text("Delete", color = RedErr) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } }
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
//  Components
// ═══════════════════════════════════════════════════════════════════════



@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreScreen(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onHome: () -> Unit,
    onServers: () -> Unit,
    onLogs: () -> Unit
) {
    val context = LocalContext.current
    val version = remember {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            "${info.versionName ?: "Unknown"} ($code)"
        } catch (_: Exception) { "Unknown" }
    }
    val socials = listOf(
        Triple("Facebook", SecureStrings.facebookUrl, Icons.Default.Public),
        Triple("YouTube", SecureStrings.youtubeUrl, Icons.Default.PlayCircle),
        Triple("Telegram", SecureStrings.telegramUrl, Icons.AutoMirrored.Filled.Send),
        Triple("WhatsApp", SecureStrings.whatsappUrl, Icons.Default.Chat)
    )
    val proxyPrefs = remember { context.getSharedPreferences(ProxyShareService.PREFS, Context.MODE_PRIVATE) }
    var httpEnabled by remember { mutableStateOf(proxyPrefs.getBoolean("http_running", false)) }
    var socksEnabled by remember { mutableStateOf(proxyPrefs.getBoolean("socks_running", false)) }
    var proxyIp by remember { mutableStateOf(proxyPrefs.getString("local_ip", "").orEmpty()) }
    var httpPortText by remember { mutableStateOf(proxyPrefs.getInt("http_port", ProxyShareService.DEFAULT_HTTP_PORT).toString()) }
    var socksPortText by remember { mutableStateOf(proxyPrefs.getInt("socks_port", ProxyShareService.DEFAULT_SOCKS_PORT).toString()) }
    LaunchedEffect(Unit) {
        while (true) {
            httpEnabled = proxyPrefs.getBoolean("http_running", false)
            socksEnabled = proxyPrefs.getBoolean("socks_running", false)
            proxyIp = proxyPrefs.getString("local_ip", "").orEmpty()
            delay(1000)
        }
    }
    fun copyProxy(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }
    Scaffold(
        containerColor = Bg,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("ON Tunnel", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = TextMain
                )
            )
        },
        bottomBar = {
            HomeConfigLogsBottomBar(
                selectedTab = "MORE",
                onHome = onHome,
                onConfig = onServers,
                onLogs = onLogs,
                onMore = {}
            )
        }
    ) { innerPadding ->
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val headShape = RoundedCornerShape(26.dp)
            Row(
                Modifier.fillMaxWidth().clip(headShape)
                    .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.30f), SurfaceC)))
                    .border(1.dp, Accent.copy(alpha = 0.30f), headShape)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(Accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Shield, null, tint = Accent, modifier = Modifier.size(30.dp)) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("ON Tunnel", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Version $version", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
        item {
            SettingsCard(title = "Appearance", icon = Icons.Default.Palette) {
                ThemeTiles(themeMode, onThemeChange)
            }
        }
        item {
            SettingsCard(title = "Internet sharing", icon = Icons.Default.Wifi) {
                Text(
                    "Share this phone's connection with devices on the same Wi-Fi network or hotspot. Keep sharing off on public networks.",
                    color = TextMuted, fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = httpPortText,
                    onValueChange = { httpPortText = it.filter(Char::isDigit).take(5) },
                    label = { Text("HTTP proxy port") },
                    singleLine = true,
                    enabled = !httpEnabled,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("HTTP Proxy", color = TextMain, fontWeight = FontWeight.SemiBold)
                        Text(if (httpEnabled) "Running at $proxyIp:$httpPortText" else "Stopped", color = TextMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = httpEnabled,
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = OnHero),
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val port = httpPortText.toIntOrNull()
                                if (port == null || port !in 1024..65535) {
                                    Toast.makeText(context, "Enter a port from 1024 to 65535", Toast.LENGTH_SHORT).show()
                                } else ProxyShareService.start(context, "http", port)
                            } else ProxyShareService.stop(context, "http")
                        }
                    )
                }
                if (httpEnabled && proxyIp.isNotBlank()) {
                    TextButton(onClick = { copyProxy("HTTP proxy", proxyIp + ":" + httpPortText) }) {
                        Icon(Icons.Default.ContentCopy, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy HTTP address")
                    }
                }
                Divider(color = TextMuted.copy(alpha = 0.2f))
                OutlinedTextField(
                    value = socksPortText,
                    onValueChange = { socksPortText = it.filter(Char::isDigit).take(5) },
                    label = { Text("SOCKS5 proxy port") },
                    singleLine = true,
                    enabled = !socksEnabled,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SOCKS5 Proxy", color = TextMain, fontWeight = FontWeight.SemiBold)
                        Text(if (socksEnabled) "Running at $proxyIp:$socksPortText" else "Stopped", color = TextMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = socksEnabled,
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = OnHero),
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val port = socksPortText.toIntOrNull()
                                if (port == null || port !in 1024..65535) {
                                    Toast.makeText(context, "Enter a port from 1024 to 65535", Toast.LENGTH_SHORT).show()
                                } else ProxyShareService.start(context, "socks", port)
                            } else ProxyShareService.stop(context, "socks")
                        }
                    )
                }
                if (socksEnabled && proxyIp.isNotBlank()) {
                    TextButton(onClick = { copyProxy("SOCKS5 proxy", "socks5://" + proxyIp + ":" + socksPortText) }) {
                        Icon(Icons.Default.ContentCopy, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy SOCKS5 address")
                    }
                }
                Text(
                    "The proxy listens on the phone's private network address. Other devices on this network can use it; no username or password is required.",
                    color = TextMuted, fontSize = 11.sp
                )
            }
        }
        item {
            SettingsCard(title = "Social channels", icon = Icons.Default.Groups) {
                socials.forEach { (label, url, icon) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Could not open $label", Toast.LENGTH_SHORT).show()
                                }
                            }.padding(vertical = 11.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = label, tint = Accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(label, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Default.OpenInNew, contentDescription = "Open $label", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    "Follow ON Tunnel on Facebook, YouTube, Telegram and WhatsApp.",
                    color = TextMuted, fontSize = 11.sp
                )
            }
        }
        item {
            SettingsCard(title = "Support ON Tunnel", icon = Icons.Default.Favorite) {
                Text(
                    "If you enjoy using ON Tunnel, you can support its development with a voluntary donation through PayPal. Thank you for your support!",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://paypal.me/radwanbenssaghir"))
                                )
                            } catch (_: Exception) {
                                Toast.makeText(context, "Could not open PayPal", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = "Donate",
                        tint = Color(0xFF0070BA),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Donate with PayPal", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("paypal.me/radwanbenssaghir", color = TextMuted, fontSize = 11.sp)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = "Open PayPal", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
        item {
            SettingsCard(title = "About", icon = Icons.Default.Info) {
                Text("ON Tunnel", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text("Version $version", color = TextMuted, fontSize = 13.sp)
                Text("Android VPN client", color = TextMuted, fontSize = 12.sp)
            }
        }
    }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(SurfaceC)
            .border(1.dp, TextMuted.copy(alpha = 0.12f), shape)
            .padding(16.dp)
    ) {
        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, null, tint = Accent, modifier = Modifier.size(19.dp)) }
                Spacer(Modifier.width(10.dp))
            }
            Text(title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

/** Light / Dark / System selector tiles. */
@Composable
private fun ThemeTiles(themeMode: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            Triple("system", "System", Icons.Default.SettingsBrightness),
            Triple("light", "Light", Icons.Default.LightMode),
            Triple("dark", "Dark", Icons.Default.DarkMode)
        ).forEach { (value, label, icon) ->
            val on = themeMode == value
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (on) Accent.copy(alpha = 0.16f) else SurfaceHigh.copy(alpha = 0.5f))
                    .border(1.5.dp, if (on) Accent else Color.Transparent, shape)
                    .clickable { onChange(value) }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, null, tint = if (on) Accent else TextMuted, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(6.dp))
                Text(label, color = if (on) Accent else TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun formatElapsed(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

@Composable
private fun ConnectHero(
    status: VpnStatus,
    detail: String?,
    serverName: String?,
    serverBadge: String?,
    busyLocked: Boolean,
    onClick: () -> Unit
) {
    val active = status == VpnStatus.Connected || status == VpnStatus.Connecting
    val target = when (status) {
        VpnStatus.Connected -> GreenOk
        VpnStatus.Disconnected -> Accent
        else -> Amber
    }
    val color by animateColorAsState(target, label = "hero")
    val label = when (status) {
        VpnStatus.Connected -> "Connected"
        VpnStatus.Connecting -> "Connecting…"
        VpnStatus.Disconnecting -> "Disconnecting…"
        VpnStatus.Disconnected -> "Not connected"
    }

    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "pulseValue"
    )

    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val maxR = size.minDimension / 2f
                // static halo
                drawCircle(color.copy(alpha = 0.07f), radius = maxR * 0.86f)
                drawCircle(color.copy(alpha = 0.13f), radius = maxR * 0.66f)
                if (active) {
                    for (i in 0..1) {
                        val f = (pulse + i * 0.5f) % 1f
                        drawCircle(
                            color.copy(alpha = (1f - f) * 0.35f),
                            radius = maxR * (0.56f + 0.44f * f),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }
            }
            Box(
                Modifier.size(128.dp)
                    .shadow(18.dp, CircleShape, ambientColor = color, spotColor = color)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f))))
                    .clickable(enabled = !busyLocked, onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = "Connect", tint = OnHero, modifier = Modifier.size(56.dp))
            }
            if (status == VpnStatus.Connecting || status == VpnStatus.Disconnecting) {
                CircularProgressIndicator(Modifier.size(150.dp), color = color, strokeWidth = 3.dp)
            }
        }
        Text(label, color = color, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        val sub = when {
            status == VpnStatus.Connected -> ""
            !detail.isNullOrBlank() -> detail
            status == VpnStatus.Disconnected -> "Tap the button to connect"
            else -> ""
        }
        if (sub.isNotEmpty()) {
            Text(sub, color = TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.clip(RoundedCornerShape(24.dp)).background(SurfaceC)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Dns, null, tint = Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                serverName ?: "No server selected",
                color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)
            )
            if (serverBadge != null) {
                Spacer(Modifier.width(8.dp))
                BadgeChip(serverBadge)
            }
        }
    }
}

@Composable
private fun HtmlServerNote(html: String) {
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            TextView(context).apply {
                textSize = 11f
                setTextColor(android.graphics.Color.GRAY)
                linksClickable = true
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { view ->
            view.text = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
            view.movementMethod = LinkMovementMethod.getInstance()
        }
    )
}

@Composable
private fun BadgeChip(text: String) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Accent.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(text, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ErrorCard(text: String, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RedErr.copy(alpha = 0.12f))
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = RedErr, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Dismiss", tint = RedErr) }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Accent, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
    }
}

private fun badgeFor(entry: ServerEntry): String =
    if (entry.isSsh) SshProfile.fromJson(entry.config)?.badge() ?: "SSH"
    else if (entry.isOpenVpn) OvpnProfile.fromJson(entry.config)?.badge() ?: "OpenVPN"
    else v2rayBadge(entry.config)

/** Reads the first outbound of the generated Xray config, e.g. "VLESS · WS · TLS". */
private fun v2rayBadge(config: String): String = try {
    val outbound = JSONObject(config).getJSONArray("outbounds").getJSONObject(0)
    val protocol = outbound.optString("protocol").uppercase()
    val stream = outbound.optJSONObject("streamSettings")
    val network = stream?.optString("network").orEmpty().uppercase()
    val security = stream?.optString("security").orEmpty().uppercase()
    listOf(protocol, network, security.takeIf { it != "NONE" }.orEmpty())
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { "V2Ray" }
} catch (_: Exception) {
    "V2Ray"
}

@Composable
private fun PasteDialog(
    title: String,
    initial: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceC,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                placeholder = { Text("Paste VLESS / VMess / Trojan / JSON / .ovpn") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp)
            )
        },
        confirmButton = { Button(onClick = { onConfirm(text) }) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun displayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (_: Exception) {
    null
}

// ═══════════════════════════════════════════════════════════════════════
//  Subscription (unchanged behaviour)
// ═══════════════════════════════════════════════════════════════════════

private fun isSubscriptionConfigured(): Boolean =
    SUBSCRIPTION_URL.isNotBlank() &&
        !SUBSCRIPTION_URL.contains("example.com") &&
        (SUBSCRIPTION_URL.startsWith(SecureStrings.httpPrefix) || SUBSCRIPTION_URL.startsWith(SecureStrings.httpsPrefix))

/** Supports plain text (one link per line) and base64-encoded subscription bodies. */
private fun downloadSubscriptionBody(context: Context, url: String): String {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val active = manager?.activeNetwork
    val allInternetNetworks = manager?.allNetworks
        ?.filter { network ->
            manager.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.orEmpty()
    // Prefer ON Tunnel's VPN network explicitly. The app itself is excluded from
    // the VPN tunnel to prevent routing loops, so default URL.openConnection()
    // would otherwise use the phone's underlying network.
    val vpnNetworks = allInternetNetworks.filter { network ->
        manager?.getNetworkCapabilities(network)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }
    val candidates = buildList {
        vpnNetworks.forEach { if (it !in this) add(it) }
        if (active != null && active !in this) add(active)
        allInternetNetworks.forEach { if (it !in this) add(it) }
    }
    val routes: List<Network?> = if (candidates.isEmpty()) listOf(null) else candidates
    val failures = mutableListOf<String>()

    for (network in routes) {
        repeat(3) { attempt ->
            var connection: HttpURLConnection? = null
            try {
                val opened = network?.openConnection(URL(url)) ?: URL(url).openConnection()
                connection = (opened as HttpURLConnection).apply {
                    connectTimeout = 60000
                    readTimeout = 120000
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 ONTunnel/1.2")
                    setRequestProperty("Accept", "text/plain, */*")
                }
                val code = connection.responseCode
                if (code !in 200..299) error("HTTP $code")
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                if (body.isBlank()) error("Subscription is empty")
                return body
            } catch (e: Exception) {
                failures += (e.message ?: "Network error")
                if (attempt < 2) Thread.sleep(1500L * (attempt + 1))
            } finally {
                connection?.disconnect()
            }
        }
    }
    error(failures.lastOrNull() ?: "No internet route available")
}

private fun fetchAndParseSubscription(context: Context, url: String): Result<List<ServerEntry>> = runCatching {
    val body = SubscriptionSync.downloadBodyForForeground(context, url)

    val lines = tryDecodeSubscription(body).lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }
    val entries = mutableListOf<ServerEntry>()
    val errors = mutableListOf<String>()
    for (line in lines) {
        try {
            if (
                line.startsWith("ontunnel://server/", ignoreCase = true) ||
                line.startsWith("ovpn://", ignoreCase = true) ||
                line.startsWith("ssh://", ignoreCase = true) ||
                line.startsWith("v2ray://", ignoreCase = true)
            ) {
                // ON Tunnel protocol-specific URIs carry complete SSH/OpenVPN/V2Ray profiles.
                // Every entry fetched from the built-in subscription is locked and marked
                // as a subscription entry, regardless of flags embedded in the URI.
                val imported = ServerTransfer.importText(line)
                entries += imported.map { it.copy(locked = true, subscription = true) }
            } else {
                // Standard V2Ray subscription links (VLESS / VMess / Trojan).
                val parsed = V2RayConfigParser.parse(line)
                entries += ServerEntry(
                    name = parsed.name,
                    config = parsed.config,
                    uri = parsed.uri,
                    locked = true,
                    subscription = true
                )
            }
        } catch (e: Exception) {
            errors += (e.message ?: "parse error")
        }
    }
    if (entries.isEmpty()) {
        error(
            if (lines.isEmpty()) "No servers found in subscription"
            else "Parsed 0/${lines.size} lines. First error: ${errors.firstOrNull() ?: "unknown"}"
        )
    }
    entries
}

private fun tryDecodeSubscription(body: String): String {
    if (body.contains("://") || body.trimStart().startsWith("{")) return body
    for (flag in listOf(Base64.DEFAULT, Base64.URL_SAFE or Base64.NO_WRAP, Base64.DEFAULT or Base64.NO_WRAP)) {
        try {
            val decoded = String(Base64.decode(body, flag), Charsets.UTF_8).trim()
            if (decoded.contains("://") || decoded.startsWith("{")) return decoded
        } catch (_: Exception) { }
    }
    return body
}


@Composable
private fun HomeConfigLogsBottomBar(
    selectedTab: String,
    onHome: () -> Unit,
    onConfig: () -> Unit,
    onLogs: () -> Unit,
    onMore: () -> Unit = {}
) {
    Column {
        Divider(color = TextMuted.copy(alpha = 0.12f))
        NavigationBar(containerColor = SurfaceC, tonalElevation = 0.dp) {
            NavigationBarItem(
                selected = selectedTab == "HOME",
                onClick = onHome,
            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
            label = { Text("HOME") },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = Accent.copy(alpha = 0.18f),
                selectedIconColor = Accent, selectedTextColor = Accent,
                unselectedIconColor = TextMuted, unselectedTextColor = TextMuted
            )
        )
        NavigationBarItem(
            selected = selectedTab == "LOGS",
            onClick = onLogs,
            icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "Logs") },
            label = { Text("LOGS") },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = Accent.copy(alpha = 0.18f),
                selectedIconColor = Accent, selectedTextColor = Accent,
                unselectedIconColor = TextMuted, unselectedTextColor = TextMuted
            )
        )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogsScreen(onBack: () -> Unit, onConfig: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(AppLogs.read(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            entries = AppLogs.read(context)
            delay(900)
        }
    }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(50.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AdWebView(
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        html = ONTUNNEL_BANNER_HTML,
                        baseUrl = ADSTERRA_PUBLISHER_SITE,
                        openClickedLinksExternally = true
                    )
                }
                HomeConfigLogsBottomBar(
                    selectedTab = "LOGS",
                    onHome = onBack,
                    onConfig = onConfig,
                    onLogs = {},
                    onMore = onMore
                )
            }
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Logs", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        val content = entries.joinToString("\n") { "${it.time}  ${it.message}" }
                        if (content.isBlank()) {
                            Toast.makeText(context, "No logs to copy", Toast.LENGTH_SHORT).show()
                        } else {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ON Tunnel Logs", content))
                            Toast.makeText(context, "Logs copied", Toast.LENGTH_SHORT).show()
                        }
                    }) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy logs") }
                    IconButton(onClick = { AppLogs.clear(context); entries = emptyList() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear logs", tint = RedErr)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = TextMain
                )
            )
        }
    ) { padding ->
        if (entries.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.ReceiptLong, null, tint = Accent, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("No logs yet", color = TextMain, fontWeight = FontWeight.SemiBold)
                Text("Connection events and errors will appear here.", color = TextMuted, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries.reversed(), key = { it.id }) { entry ->
                    val m = entry.message.lowercase()
                    val lvl = when {
                        listOf("fail", "error", "denied", "timeout", "refused", "invalid").any { it in m } -> RedErr
                        listOf("disconnect", "stopp", "closed").any { it in m } -> Amber
                        listOf("connected", "success", "started", "ready").any { it in m } -> GreenOk
                        else -> Accent
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceC)
                            .height(IntrinsicSize.Min)
                    ) {
                        Box(Modifier.width(4.dp).fillMaxHeight().background(lvl))
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(entry.time, color = lvl, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                entry.message, color = TextMain, fontSize = 12.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}
// ═══════════════════════════════════════════════════════════════════════════
//  New home screen: compact connect panel on top + server list on the same page
// ═══════════════════════════════════════════════════════════════════════════

/** "🇺🇸 IAM 6" -> ("🇺🇸", "IAM 6"). Flag is empty when the name has no leading flag emoji. */
private fun splitFlag(name: String): Pair<String, String> {
    val t = name.trim()
    if (t.isEmpty()) return "" to t
    val cp1 = t.codePointAt(0)
    val len1 = Character.charCount(cp1)
    if (cp1 in 0x1F1E6..0x1F1FF && t.length > len1) {
        val cp2 = t.codePointAt(len1)
        if (cp2 in 0x1F1E6..0x1F1FF) {
            val end = len1 + Character.charCount(cp2)
            val rest = t.substring(end).trim()
            return t.substring(0, end) to rest.ifEmpty { t }
        }
    }
    return "" to t
}

/**
 * host:port for servers the user added himself. Subscription / locked servers never
 * expose their address (same rule as before), so they return null.
 */
private fun endpointFor(entry: ServerEntry): String? {
    if (entry.locked || entry.subscription || entry.isSsh || entry.isOpenVpn) return null
    return try {
        val ob = JSONObject(entry.config).getJSONArray("outbounds").getJSONObject(0)
        val st = ob.optJSONObject("settings")
        val node = st?.optJSONArray("vnext")?.optJSONObject(0)
            ?: st?.optJSONArray("servers")?.optJSONObject(0)
        val addr = node?.optString("address").orEmpty()
        if (node == null || addr.isBlank()) null else "$addr:${node.optInt("port")}"
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun rememberElapsed(status: VpnStatus): Long {
    var elapsed by remember { mutableStateOf(0L) }
    LaunchedEffect(status) {
        elapsed = 0L
        if (status == VpnStatus.Connected) {
            while (true) {
                delay(1000)
                elapsed += 1
            }
        }
    }
    return elapsed
}

@Composable
private fun statusColor(status: VpnStatus): Color {
    val target = when (status) {
        VpnStatus.Connected -> GreenOk
        VpnStatus.Disconnected -> TextMuted
        else -> Amber
    }
    val c by animateColorAsState(target, label = "statusColor")
    return c
}

/** Compact circular connect control, inspired by v2rayNG. */
@Composable
private fun ConnectFab(status: VpnStatus, busyLocked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val target = when (status) {
        VpnStatus.Connected -> RedErr
        VpnStatus.Disconnected -> Accent
        else -> Amber
    }
    val color by animateColorAsState(target, label = "fab")
    Box(
        modifier.size(62.dp)
            .shadow(12.dp, CircleShape, ambientColor = color, spotColor = color)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.78f))))
            .clickable(enabled = !busyLocked, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            VpnStatus.Connecting, VpnStatus.Disconnecting ->
                CircularProgressIndicator(Modifier.size(26.dp), color = OnHero, strokeWidth = 2.5.dp)
            VpnStatus.Connected ->
                Icon(Icons.Default.Stop, "Disconnect", tint = OnHero, modifier = Modifier.size(30.dp))
            else ->
                Icon(Icons.Default.PlayArrow, "Connect", tint = OnHero, modifier = Modifier.size(34.dp))
        }
    }
}

@Composable
private fun ActionChip(icon: ImageVector, text: String, active: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (active) Accent.copy(alpha = 0.22f) else SurfaceHigh)
            .border(1.dp, if (active) Accent else Color.Transparent, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SearchPill(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
        cursorBrush = SolidColor(Accent),
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(SurfaceC)
                    .border(1.dp, TextMuted.copy(alpha = 0.14f), RoundedCornerShape(21.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, null, tint = TextMuted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search servers", color = TextMuted, fontSize = 14.sp)
                    inner()
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close, "Clear", tint = TextMuted,
                        modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onChange("") }
                    )
                }
            }
        }
    )
}

/** host/port of a server for latency tests only; never displayed for locked servers. */
private fun hostPortFor(entry: ServerEntry): Pair<String, Int>? {
    if (entry.isSsh || entry.isOpenVpn) return null
    return try {
        val ob = JSONObject(entry.config).getJSONArray("outbounds").getJSONObject(0)
        val st = ob.optJSONObject("settings")
        val node = st?.optJSONArray("vnext")?.optJSONObject(0)
            ?: st?.optJSONArray("servers")?.optJSONObject(0)
        val addr = node?.optString("address").orEmpty()
        val port = node?.optInt("port") ?: 0
        if (node == null || addr.isBlank() || port <= 0) null else addr to port
    } catch (_: Exception) {
        null
    }
}

/** TCP connect time in ms, or null on failure / timeout. */
private suspend fun tcpPing(host: String, port: Int): Int? = withContext(Dispatchers.IO) {
    try {
        val t0 = System.nanoTime()
        java.net.Socket().use { it.connect(java.net.InetSocketAddress(host, port), 3000) }
        ((System.nanoTime() - t0) / 1_000_000L).toInt().coerceAtLeast(1)
    } catch (_: Exception) {
        null
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    val b = bytesPerSec.toDouble()
    return when {
        b >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB/s", b / 1_048_576)
        b >= 1024 -> String.format(java.util.Locale.US, "%.0f KB/s", b / 1024)
        else -> "$bytesPerSec B/s"
    }
}

private fun formatTotal(bytes: Long): String {
    val b = bytes.toDouble()
    return when {
        b >= 1_073_741_824 -> String.format(java.util.Locale.US, "%.2f GB", b / 1_073_741_824)
        b >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB", b / 1_048_576)
        b >= 1024 -> String.format(java.util.Locale.US, "%.0f KB", b / 1024)
        else -> "$bytes B"
    }
}

/** Big centre connect button with halo + pulse rings (classic VPN-app look). */
@Composable
private fun HeroConnect(
    status: VpnStatus,
    detail: String?,
    elapsed: Long,
    busyLocked: Boolean,
    onClick: () -> Unit
) {
    val active = status == VpnStatus.Connected || status == VpnStatus.Connecting
    val target = when (status) {
        VpnStatus.Connected -> GreenOk
        VpnStatus.Disconnected -> Accent
        else -> Amber
    }
    val color by animateColorAsState(target, label = "heroColor")
    val label = when (status) {
        VpnStatus.Connected -> "Connected"
        VpnStatus.Connecting -> "Connecting…"
        VpnStatus.Disconnecting -> "Disconnecting…"
        VpnStatus.Disconnected -> "Not connected"
    }
    val infinite = rememberInfiniteTransition(label = "heroPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "heroPulseValue"
    )
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val maxR = size.minDimension / 2f
                drawCircle(color.copy(alpha = 0.06f), radius = maxR * 0.98f)
                drawCircle(color.copy(alpha = 0.10f), radius = maxR * 0.80f)
                drawCircle(color.copy(alpha = 0.16f), radius = maxR * 0.62f)
                if (active) {
                    for (i in 0..1) {
                        val f = (pulse + i * 0.5f) % 1f
                        drawCircle(
                            color.copy(alpha = (1f - f) * 0.40f),
                            radius = maxR * (0.58f + 0.42f * f),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }
            }
            Box(
                Modifier.size(150.dp)
                    .shadow(24.dp, CircleShape, ambientColor = color, spotColor = color)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.68f))))
                    .clickable(enabled = !busyLocked, onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PowerSettingsNew, contentDescription = "Connect",
                    tint = OnHero, modifier = Modifier.size(68.dp)
                )
            }
            if (status == VpnStatus.Connecting || status == VpnStatus.Disconnecting) {
                CircularProgressIndicator(Modifier.size(172.dp), color = color, strokeWidth = 4.dp)
            }
        }
        Text(label, color = color, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        if (status == VpnStatus.Connected) {
            Text(formatElapsed(elapsed), color = TextMain, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        } else {
            Text(
                if (!detail.isNullOrBlank()) detail else "Tap the button to connect",
                color = TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

@Composable
private fun StatCard(icon: ImageVector, title: String, speed: String, total: String, tint: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.clip(shape).background(SurfaceC)
            .border(1.dp, TextMuted.copy(alpha = 0.12f), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = TextMuted, fontSize = 11.sp)
            Text(speed, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(total, color = TextMuted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

/** "Selected server" card like the location picker in popular VPN apps. */
@Composable
private fun SelectedServerCard(selected: ServerEntry?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val flagAndTitle = remember(selected?.name) { splitFlag(selected?.name.orEmpty()) }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(SurfaceC)
            .border(1.dp, Accent.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            if (flagAndTitle.first.isNotEmpty()) Text(flagAndTitle.first, fontSize = 24.sp)
            else Icon(Icons.Default.Dns, null, tint = Accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Selected server", color = TextMuted, fontSize = 11.sp)
            Text(
                if (selected == null) "Choose a server" else flagAndTitle.second,
                color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (selected != null) {
                Spacer(Modifier.height(3.dp))
                BadgeChip(badgeFor(selected))
            }
        }
        Icon(Icons.Default.KeyboardArrowDown, "Change server", tint = Accent, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun HomeServersScreen(
    padding: PaddingValues,
    status: VpnStatus,
    detail: String?,
    error: String?,
    tampered: Boolean,
    onDismissError: () -> Unit,
    selected: ServerEntry?,
    servers: List<ServerEntry>,
    selectedId: String,
    isUpdating: Boolean,
    onToggleConnect: () -> Unit,
    onSelectServer: (ServerEntry) -> Unit,
    onEdit: (ServerEntry) -> Unit,
    onShareUri: (ServerEntry, Boolean) -> Unit,
    onShareJson: (ServerEntry) -> Unit,
    onExportCot: (ServerEntry) -> Unit,
    onDuplicate: (ServerEntry) -> Unit,
    onDelete: (ServerEntry) -> Unit,
    onAuto: () -> Unit,
    onRandom: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    serverManagementOnly: Boolean = false
) {
    val elapsed = rememberElapsed(status)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var sortByPing by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    // ms; -1 = timeout / unreachable; -2 = not testable
    val pings = remember { mutableStateMapOf<String, Int>() }

    // Live traffic of this app's own sockets (= real tunnel throughput)
    var rxSpeed by remember { mutableStateOf(0L) }
    var txSpeed by remember { mutableStateOf(0L) }
    var rxTotal by remember { mutableStateOf(0L) }
    var txTotal by remember { mutableStateOf(0L) }
    LaunchedEffect(status) {
        rxSpeed = 0L; txSpeed = 0L; rxTotal = 0L; txTotal = 0L
        if (status == VpnStatus.Connected) {
            val uid = android.os.Process.myUid()
            var lastRx = TrafficStats.getUidRxBytes(uid)
            var lastTx = TrafficStats.getUidTxBytes(uid)
            while (true) {
                delay(1000)
                val rx = TrafficStats.getUidRxBytes(uid)
                val tx = TrafficStats.getUidTxBytes(uid)
                if (rx >= 0 && lastRx >= 0) { rxSpeed = (rx - lastRx).coerceAtLeast(0L); rxTotal += rxSpeed }
                if (tx >= 0 && lastTx >= 0) { txSpeed = (tx - lastTx).coerceAtLeast(0L); txTotal += txSpeed }
                lastRx = rx
                lastTx = tx
            }
        }
    }

    fun testAll() {
        if (testing || servers.isEmpty()) return
        val snapshot = servers
        scope.launch {
            testing = true
            val gate = Semaphore(8)
            coroutineScope {
                snapshot.map { e ->
                    async {
                        val hp = hostPortFor(e)
                        if (hp == null) {
                            pings[e.id] = -2
                        } else {
                            gate.withPermit { pings[e.id] = tcpPing(hp.first, hp.second) ?: -1 }
                        }
                        Unit
                    }
                }.awaitAll()
            }
            testing = false
            sortByPing = true
        }
    }

    val visible = remember(servers, query, sortByPing, pings.toMap()) {
        val filtered = if (query.isBlank()) servers
        else servers.filter { it.name.contains(query.trim(), ignoreCase = true) }
        if (sortByPing && pings.isNotEmpty())
            filtered.sortedBy { e -> pings[e.id]?.takeIf { it > 0 } ?: Int.MAX_VALUE }
        else filtered
    }
    val showFab by remember { derivedStateOf { listState.firstVisibleItemIndex >= 1 } }

    Box(Modifier.fillMaxSize().padding(padding)) {
        Column(Modifier.fillMaxSize()) {
        // Keep the server heading fixed while only the server cards scroll.
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Servers", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("${servers.size}", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("Choose a server", color = TextMuted, fontSize = 13.sp)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!serverManagementOnly) {
            // 0 — hero
            item(key = "hero") {
                Column(Modifier.fillMaxWidth()) {
                    HeroConnect(status, detail, elapsed, status == VpnStatus.Disconnecting, onToggleConnect)
                    if (tampered) {
                        Spacer(Modifier.height(8.dp))
                        ErrorCard("App signature does not match the official build – connection disabled for your safety.", {})
                    }
                    if (error != null && !error.contains("Failed connect to internet", ignoreCase = true) && !error.contains("Internet connectivity probe failed", ignoreCase = true)) {
                        Spacer(Modifier.height(8.dp))
                        ErrorCard(error, onDismissError)
                    }
                }
            }
            // 1 — live stats
            item(key = "stats") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(
                        Icons.Default.ArrowDownward, "Download",
                        formatSpeed(rxSpeed), formatTotal(rxTotal), GreenOk, Modifier.weight(1f)
                    )
                    StatCard(
                        Icons.Default.ArrowUpward, "Upload",
                        formatSpeed(txSpeed), formatTotal(txTotal), Accent, Modifier.weight(1f)
                    )
                }
            }
            // 2 — selected server
            item(key = "selected") {
                Column(Modifier.fillMaxWidth()) {
                    SelectedServerCard(selected) {
                        scope.launch { listState.animateScrollToItem(3) }
                    }
                    if (!selected?.noteHtml.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        HtmlServerNote(selected!!.noteHtml)
                    }
                }
            }
            }
            if (serverManagementOnly && (tampered || error != null)) {
                item(key = "server_status_messages") {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        if (tampered) ErrorCard("App signature does not match the official build – connection disabled for your safety.", {})
                        if (error != null && !error.contains("Failed connect to internet", ignoreCase = true) && !error.contains("Internet connectivity probe failed", ignoreCase = true)) {
                            ErrorCard(error, onDismissError)
                        }
                    }
                }
            }
            // 4+ — servers
            if (visible.isEmpty()) {
                item(key = "empty_servers") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.CloudOff, null, tint = TextMuted, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (servers.isEmpty()) "Empty config" else "No results",
                            color = TextMuted, fontWeight = FontWeight.Bold, fontSize = 20.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (servers.isEmpty()) "Tap + to add a server or refresh to update your list."
                            else "Try a different search.",
                            color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(visible, key = { it.id }) { entry ->
                    ServerCard(
                        entry = entry,
                        selected = entry.id == selectedId,
                        connected = status == VpnStatus.Connected && entry.id == selectedId,
                        connecting = status == VpnStatus.Connecting && entry.id == selectedId,
                        testing = testing && pings[entry.id] == null,
                        failed = status == VpnStatus.Disconnected && entry.id == selectedId && !error.isNullOrBlank(),
                        ping = pings[entry.id],
                        onSelect = { onSelectServer(entry) },
                        onEdit = { onEdit(entry) },
                        onShareUri = { locked -> onShareUri(entry, locked) },
                        onShareJson = { onShareJson(entry) },
                        onExportCot = { onExportCot(entry) },
                        onDuplicate = { onDuplicate(entry) },
                        onDelete = { onDelete(entry) }
                    )
                }
            }
        }
        }
        }
        ConnectFab(
            status = status,
            busyLocked = status == VpnStatus.Disconnecting,
            onClick = onToggleConnect,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp)
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ServerCard(
    entry: ServerEntry,
    selected: Boolean,
    connected: Boolean,
    connecting: Boolean = false,
    testing: Boolean = false,
    failed: Boolean = false,
    ping: Int? = null,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onShareUri: (Boolean) -> Unit,
    onShareJson: () -> Unit,
    onExportCot: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var actionsOpen by remember(entry.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val ring = when {
        connected -> GreenOk
        selected -> Accent
        else -> TextMuted.copy(alpha = 0.14f)
    }
    val flagAndTitle = remember(entry.name) { splitFlag(entry.name) }
    val hasFailedStatus = failed || ping == -1 || (ping != null && ping < 0)
    var failedStatusDismissed by rememberSaveable(entry.id) { mutableStateOf(false) }
    LaunchedEffect(failed, ping) {
        if (!hasFailedStatus) {
            failedStatusDismissed = false
        } else if (!failedStatusDismissed) {
            delay(3000)
            failedStatusDismissed = true
        }
    }
    val showFailedStatus = hasFailedStatus && !failedStatusDismissed

    Box(
        Modifier.fillMaxWidth().combinedClickable(
            onClick = onSelect,
            onLongClick = { if (!entry.subscription) actionsOpen = true }
        )
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(
                    if (selected) Brush.horizontalGradient(listOf(Accent.copy(alpha = 0.20f), SurfaceHigh))
                    else Brush.horizontalGradient(listOf(SurfaceC, SurfaceC))
                )
                .border(BorderStroke(if (selected) 1.5.dp else 0.8.dp, ring), shape)
                .padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .background((if (connected) GreenOk else Accent).copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    when {
                        entry.isSsh -> Icons.Default.VpnKey
                        entry.isOpenVpn -> Icons.Default.Shield
                        else -> Icons.Default.Dns
                    },
                    contentDescription = "Server type",
                    tint = if (connected) GreenOk else Accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (flagAndTitle.first.isNotEmpty()) {
                    Text(flagAndTitle.first, fontSize = 16.sp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    flagAndTitle.second,
                    color = TextMain,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            // GitHub subscription servers are read-only; selection is shown only by the check mark.
            if (testing || (selected && (connecting || connected || showFailedStatus || (ping != null && ping > 0)))) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            testing || connecting -> "Testing"
                            connected -> "Connected"
                            showFailedStatus -> "Failed"
                            ping != null && ping > 0 -> "Connected"
                            else -> "Failed"
                        },
                        color = when {
                            testing || connecting -> Amber
                            connected || (ping != null && ping > 0) -> GreenOk
                            else -> RedErr
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
 
            if (selected) {
                Box(
                    Modifier.padding(horizontal = 4.dp).size(22.dp).clip(CircleShape)
                        .background(if (connected) GreenOk else Accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, "Selected server", tint = OnHero, modifier = Modifier.size(12.dp))
                }
            }
            // No lock or trailing action icon on server cards; long-press opens actions.
        }

        DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
            if (!entry.locked && !entry.subscription) {
                DropdownMenuItem(
                    text = { Text("Edit server") },
                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                    onClick = { actionsOpen = false; onEdit() }
                )
            }
            DropdownMenuItem(
                text = { Text("Copy server URI") },
                leadingIcon = { Icon(Icons.Default.Link, null) },
                onClick = { actionsOpen = false; onShareUri(entry.locked) }
            )
            DropdownMenuItem(
                text = { Text("Copy server JSON") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                onClick = { actionsOpen = false; onShareJson() }
            )
            if (!entry.locked && !entry.subscription) {
                DropdownMenuItem(
                    text = { Text("Export server (.cot)") },
                    leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                    onClick = { actionsOpen = false; onExportCot() }
                )
            }
            if (!entry.subscription) {
                DropdownMenuItem(
                    text = { Text("Duplicate server") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                    onClick = { actionsOpen = false; onDuplicate() }
                )
                DropdownMenuItem(
                    text = { Text("Delete server") },
                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = RedErr) },
                    onClick = { actionsOpen = false; onDelete() }
                )
            }
        }
    }
}
