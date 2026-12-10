package com.ytkids.liste

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** YouTube IFrame oynatıcısını taşıyan WebView. Telefonda da araba ekranında da aynı sınıf kullanılır. */
@SuppressLint("SetJavaScriptEnabled")
class YouTubePlayer(context: Context, private val olaylar: Olaylar) {

    interface Olaylar {
        fun hazir()
        fun durumDegisti(durum: Int)
        fun hata(kod: Int)
    }

    val webView: WebView = WebView(context)
    private val ana = Handler(Looper.getMainLooper())
    private var hazir = false
    private var bekleyen: (() -> Unit)? = null

    init {
        webView.setBackgroundColor(Color.BLACK)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
        }
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            // Oynatıcı dışındaki hiçbir bağlantı açılmasın (YouTube'a geçiş, öneri videoları vb.)
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        webView.addJavascriptInterface(Kopru(), "Android")
        webView.loadDataWithBaseURL(KOKEN, sayfa(), "text/html", "utf-8", null)
    }

    fun yukle(videoId: String) = calistir("yukle('$videoId')")
    fun oynat() = calistir("oynat()")
    fun duraklat() = calistir("duraklat()")

    fun yokEt() {
        webView.removeJavascriptInterface("Android")
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
    }

    private fun calistir(js: String) {
        if (hazir) webView.evaluateJavascript(js, null)
        else {
            val onceki = bekleyen
            bekleyen = { onceki?.invoke(); webView.evaluateJavascript(js, null) }
        }
    }

    private inner class Kopru {
        @JavascriptInterface
        fun hazir() = ana.post {
            hazir = true
            bekleyen?.invoke()
            bekleyen = null
            olaylar.hazir()
        }

        @JavascriptInterface
        fun durum(d: Int) = ana.post { olaylar.durumDegisti(d) }

        @JavascriptInterface
        fun hata(k: Int) = ana.post { olaylar.hata(k) }
    }

    companion object {
        const val BITTI = 0
        const val OYNUYOR = 1
        const val DURAKLADI = 2

        // YouTube gömülü oynatıcı, bir köken (origin/referrer) olmadan 152/153 hatası verebiliyor.
        private const val KOKEN = "https://com.ytkids.liste"

        private fun sayfa() = """
<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;padding:0;height:100%;background:#000;overflow:hidden}#p{position:absolute;inset:0;width:100%;height:100%}</style>
</head><body><div id="p"></div>
<script>
var player=null, hazir=false;
var tag=document.createElement('script'); tag.src='https://www.youtube.com/iframe_api';
document.head.appendChild(tag);
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',
    playerVars:{autoplay:1,playsinline:1,controls:1,rel:0,fs:0,iv_load_policy:3,modestbranding:1,disablekb:1,
      origin:'$KOKEN',widget_referrer:'$KOKEN'},
    events:{
      onReady:function(){hazir=true;Android.hazir();},
      onStateChange:function(e){Android.durum(e.data);},
      onError:function(e){Android.hata(e.data);}
    }});
}
function yukle(id){ if(player) player.loadVideoById(id); }
function oynat(){ if(player) player.playVideo(); }
function duraklat(){ if(player) player.pauseVideo(); }
</script></body></html>
"""
    }
}
