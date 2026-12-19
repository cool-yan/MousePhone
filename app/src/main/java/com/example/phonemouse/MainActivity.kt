package com.example.phonemouse

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var setup: LinearLayout
    private lateinit var input: EditText
    private lateinit var msg: TextView
    private var trusted = ""   // 只对这个 host:port 放行自签名证书

    private val prefs by lazy { getSharedPreferences("cfg", Context.MODE_PRIVATE) }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // 屏幕常亮

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                    // 只放行你填写的那一台电脑，其他地址的证书错误一律拒绝
                    if (Uri.parse(e.url).authority == trusted) h.proceed() else h.cancel()
                }

                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame) showSetup("无法连接：${e.description}\n请检查 IP、网络和电脑防火墙")
                }
            }
        }

        setup = buildSetup()
        root.addView(web)
        root.addView(setup)
        setContentView(root)

        val saved = prefs.getString("addr", "") ?: ""
        if (saved.isNotEmpty()) connect(saved) else showSetup("")
    }

    private fun buildSetup(): LinearLayout {
        val pad = (24 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(Color.parseColor("#111111"))
        }
        box.addView(TextView(this).apply {
            text = "手机鼠标"
            textSize = 24f
            setTextColor(Color.WHITE)
        })
        box.addView(TextView(this).apply {
            text = "填写电脑上终端显示的地址（IP:端口）"
            setTextColor(Color.LTGRAY)
            setPadding(0, pad / 2, 0, pad / 2)
        })
        input = EditText(this).apply {
            hint = "例如 172.20.10.3:8443"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setSingleLine()
        }
        box.addView(input)
        box.addView(Button(this).apply {
            text = "连接"
            setOnClickListener { connect(input.text.toString()) }
        })
        msg = TextView(this).apply {
            setTextColor(Color.parseColor("#f87171"))
            setPadding(0, pad / 2, 0, 0)
        }
        box.addView(msg)
        return box
    }

    private fun connect(raw: String) {
        var addr = raw.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (addr.isEmpty()) { showSetup("请输入地址"); return }
        if (!addr.contains(":")) addr += ":8443"
        trusted = addr
        prefs.edit().putString("addr", addr).apply()
        setup.visibility = View.GONE
        web.visibility = View.VISIBLE
        web.loadUrl("https://$addr")
    }

    private fun showSetup(message: String) {
        msg.text = message
        input.setText(trusted.ifEmpty { prefs.getString("addr", "") ?: "" })
        web.visibility = View.GONE
        setup.visibility = View.VISIBLE
    }

    private fun press(btn: String, down: Boolean) {
        web.evaluateJavascript("window.volBtn&&window.volBtn('$btn',$down)", null)
    }

    // 音量+ = 左键，音量- = 右键；拦截后不会弹出系统音量条
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val k = e.keyCode
        if ((k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)
            && web.visibility == View.VISIBLE
        ) {
            val btn = if (k == KeyEvent.KEYCODE_VOLUME_UP) "left" else "right"
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) press(btn, true)
            else if (e.action == KeyEvent.ACTION_UP) press(btn, false)
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onPause() {
        // 切到后台时松开按键，避免鼠标键卡住
        if (web.visibility == View.VISIBLE) { press("left", false); press("right", false) }
        super.onPause()
    }

    // 返回键 = 回到地址设置界面（换 IP 用）
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.visibility == View.VISIBLE) showSetup("") else super.onBackPressed()
    }
}
