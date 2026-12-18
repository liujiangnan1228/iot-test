package com.example.iot_test.companion

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * 伴生模块入口：独立 APK，单独安装即可运行，数据来自主 App 的 ContentProvider。
 */
class CompanionMainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_companion_main)
    }
}