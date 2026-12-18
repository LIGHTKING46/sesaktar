package com.example.sesaktar

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var btn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "Ses Aktar"; textSize = 30f; gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 16f; gravity = Gravity.CENTER; setPadding(0, 32, 0, 48)
        }
        btn = Button(this).apply { textSize = 18f; setOnClickListener { toggle() } }
        root.addView(title); root.addView(status); root.addView(btn)
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun toggle() {
        val i = Intent(this, AudioService::class.java)
        if (AudioService.active) { i.action = "STOP"; startService(i) }
        else startForegroundService(i)
        btn.postDelayed({ refresh() }, 400)
    }

    private fun refresh() {
        if (AudioService.active) {
            status.text = "Dinleniyor...\nŞimdi bilgisayardaki programdan Başlat'a bas"
            btn.text = "Durdur"
        } else {
            status.text = "Kapalı"
            btn.text = "Başlat"
        }
    }
}
