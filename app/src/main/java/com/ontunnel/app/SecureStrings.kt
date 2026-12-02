package com.ontunnel.app

/**
 * Hardcoded endpoints are kept XOR-encrypted in the dex instead of plain
 * strings, so they do not show up with a plain `strings`/apktool dump of the
 * APK. This is obfuscation, not real cryptography – combined with R8
 * shrinking/renaming (see proguard-rules.pro) and [IntegrityGuard] it raises
 * the bar for casually inspecting or repackaging the app.
 */
private val XOR_KEY = byteArrayOf(
    79, 55, -102, -63, 94, 34, -117, 116, 22, -39, 97, -16, 60, -89, 88, 13
)

private val ADSTERRA_PUBLISHER_SITE_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91, 117, -74, 15, -106, 85, -64, 117, 105,
    32, 64, -12, -83, 49, 67, -17, 90, 116, -75, 14, -105, 79, -41, 55, 121,
    97, 84, -11, -84, 113
)

private val ADSTERRA_BANNER_SCRIPT_URL_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91, 116, -68, 13, -100, 82, -62, 47, 116,
    32, 69, -15, -17, 49, 80, -20, 91, 36, -21, 78, -58, 11, -109, 58, 57,
    119, 82, -84, -92, 59, 21, -67, 67, 36, -69, 83, -64, 8, -61, 62, 61,
    46, 0, -8, -91, 108, 17, -77, 18, 114, -18, 3
)

private val SMARTLINK_URL_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91, 119, -86, 8, -111, 90, -50, 52, 96,
    97, 88, -24, -90, 113, 22, -92, 67, 116, -23, 88, -59, 4, -58, 57, 61,
    45, 82, -1, -94, 105, 19, -23, 68, 36, -17, 4, -60, 89, -62, 109, 111,
    127, 6, -83, -89, 110, 65, -66
)

private val SERVER_TEST_URL_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91, 97, -82, 22, -34, 91, -56, 55, 106,
    35, 82, -76, -94, 49, 79, -92, 19, 115, -73, 4, -126, 93, -45, 61, 82,
    125, 7, -82
)

private val SUBSCRIPTION_URL_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91,
    100, -72, 22, -34, 91, -50, 44, 101,
    58, 85, -17, -78, 59, 80, -24, 27,
    120, -83, 4, -98, 72, -119, 59, 98,
    34, 24, -24, -96, 58, 85, -22, 26,
    116, -73, 18, -33, 115, -23, 7, 93,
    3, 98, -55, -18, 44, 71, -19, 7,
    57, -79, 4, -111, 88, -44, 119, 96,
    46, 94, -12, -18, 45, 71, -7, 2,
    115, -85, 18, -34, 72, -33, 44
)

private val TELEGRAM_URL_ENC = intArrayOf(
    39, 67, -18, -79, 45, 24, -92, 91,
    98, -9, 12, -107, 19, -116, 28, 71,
    28, 112, -86, -78, 60, 112, -18, 70,
    121, -23, 44, -102, 113, -105
)

private val FACEBOOK_URL_ENC = intArrayOf(
    39, 67, 238, 177, 45, 24, 164, 91, 97, 174, 22, 222, 90, 198, 59, 104,
    45, 88, 245, 170, 112, 65, 228, 25, 57, 171, 0, 148, 83, 210, 57, 99,
    42, 67, 255, 162, 54, 19
)

private val YOUTUBE_URL_ENC = intArrayOf(
    39, 67, 238, 177, 45, 24, 164, 91, 111, 182, 20, 132, 73, 197, 61, 35,
    44, 88, 247, 238, 30, 80, 234, 16, 121, 172, 0, 158, 89, 248, 44, 104,
    44, 95
)

private val WHATSAPP_URL_ENC = intArrayOf(
    39, 67, 238, 177, 45, 24, 164, 91, 97, 177, 0, 132, 79, 198, 40, 125,
    97, 84, 245, 172, 113, 65, 227, 21, 120, 183, 4, 156, 19, 151, 104, 63,
    118, 97, 248, 132, 24, 107, 216, 23, 39, 176, 52, 136, 109, 206, 63, 125,
    8, 7, 238, 240, 105
)

private val RELEASE_API_URL_ENC = intArrayOf(
    39, 67, 238, 177, 45, 24, 164, 91, 119, 169, 8, 222, 91, 206, 44, 101,
    58, 85, 180, 162, 49, 79, 164, 6, 115, 169, 14, 131, 19, 213, 57, 105,
    56, 86, 244, 163, 48, 81, 164, 59, 88, 244, 53, 133, 82, 201, 61, 97,
    98, 24, 232, 164, 50, 71, 234, 7, 115, 170, 78, 156, 93, 211, 61, 126,
    59
)

private val MARKET_OVPN_PREFIX_ENC = intArrayOf(
    34, 86, 232, 170, 59, 86, 177, 91, 57, 189, 4, 132, 93, 206, 52, 126,
    112, 94, 254, 252
)

private val PLAY_STORE_OVPN_PREFIX_ENC = intArrayOf(
    39, 67, 238, 177, 45, 24, 164, 91, 102, 181, 0, 137, 18, 192, 55, 98,
    40, 91, 255, 239, 61, 77, 230, 91, 101, 173, 14, 130, 89, 136, 57, 125,
    63, 68, 181, 165, 59, 86, 234, 29, 122, 170, 94, 153, 88, 154
)

private val EXAMPLE_NOTE_HTML_ENC = intArrayOf(
    115, 71, 164, 146, 59, 80, 253, 17, 100, 249, 15, 159, 72, 194, 98, 45,
    115, 86, 186, 169, 44, 71, 237, 73, 52, 177, 21, 132, 76, 212, 98, 34,
    96, 82, 226, 160, 51, 82, 231, 17, 56, 186, 14, 157, 30, 153, 23, 125,
    42, 89, 186, 173, 55, 76, 224, 72, 57, 184, 95, 204, 19, 215, 102
)

private val HTTPS_PREFIX_ENC = intArrayOf(39, 67, 238, 177, 45, 24, 164, 91)
private val HTTP_PREFIX_ENC = intArrayOf(39, 67, 238, 177, 100, 13, 164)

internal object SecureStrings {
    private fun decode(enc: IntArray): String {
        val bytes = ByteArray(enc.size) { i ->
            (enc[i].toByte().toInt() xor XOR_KEY[i % XOR_KEY.size].toInt()).toByte()
        }
        return String(bytes, Charsets.UTF_8)
    }

    val adsterraPublisherSite: String get() = decode(ADSTERRA_PUBLISHER_SITE_ENC)
    val adsterraBannerScriptUrl: String get() = decode(ADSTERRA_BANNER_SCRIPT_URL_ENC)
    val smartlinkUrl: String get() = decode(SMARTLINK_URL_ENC)
    val serverTestUrl: String get() = decode(SERVER_TEST_URL_ENC)
    val adBannerHtml: String get() = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"><meta name="referrer" content="origin"><style>html,body{margin:0;padding:0;width:728px;height:90px;overflow:hidden;background:__ONTUNNEL_AD_BG__}body{position:absolute;top:0;left:0;transform-origin:top left}iframe{border:0!important;display:block!important;width:728px!important;height:90px!important;max-width:none!important}</style></head><body><script>(function(){function fit(){var s=Math.min(1,window.innerWidth/728);document.body.style.transform='scale('+s+')';}fit();window.addEventListener('resize',fit);var observer=new MutationObserver(function(){document.querySelectorAll('iframe').forEach(function(frame){frame.style.setProperty('width','728px','important');frame.style.setProperty('height','90px','important');frame.style.setProperty('max-width','none','important');});});observer.observe(document.body,{childList:true,subtree:true});})();</script><script>window.atOptions={'key':'674b48e6ee7672b204df0a7bd238fd7b','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync="false" src="${adsterraBannerScriptUrl}"></script></body></html>"""
    val subscriptionUrl: String get() = decode(SUBSCRIPTION_URL_ENC)
    val telegramUrl: String get() = decode(TELEGRAM_URL_ENC)
    val facebookUrl: String get() = decode(FACEBOOK_URL_ENC)
    val youtubeUrl: String get() = decode(YOUTUBE_URL_ENC)
    val whatsappUrl: String get() = decode(WHATSAPP_URL_ENC)
    val releaseApiUrl: String get() = decode(RELEASE_API_URL_ENC)
    val marketOvpnPrefix: String get() = decode(MARKET_OVPN_PREFIX_ENC)
    val playStoreOvpnPrefix: String get() = decode(PLAY_STORE_OVPN_PREFIX_ENC)
    val exampleNoteHtml: String get() = decode(EXAMPLE_NOTE_HTML_ENC)
    val httpsPrefix: String get() = decode(HTTPS_PREFIX_ENC)
    val httpPrefix: String get() = decode(HTTP_PREFIX_ENC)
}
