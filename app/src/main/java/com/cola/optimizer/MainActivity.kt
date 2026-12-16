package com.cola.optimizer

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var rootOk: Boolean? = null

    private val defaultWhitelist = setOf(
        "com.tencent.mm", "com.v2ray.ang", "com.sohu.inputmethod.sogou",
        "com.google.android.inputmethod.latin", "com.android.systemui",
        "com.android.phone", "com.android.mms", "com.android.contacts",
        "com.cola.optimizer", "android", "com.miui.home"
    )
    private fun whitelist(): MutableSet<String> {
        val p = getSharedPreferences("wl", MODE_PRIVATE)
        return p.getStringSet("pkgs", defaultWhitelist)?.toMutableSet() ?: defaultWhitelist.toMutableSet()
    }
    private fun saveWhitelist(s: Set<String>) =
        getSharedPreferences("wl", MODE_PRIVATE).edit().putStringSet("pkgs", s).apply()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        root.addView(TextView(this).apply { text = "手机优化（K80 Pro）"; textSize = 22f })
        status = TextView(this).apply { text = "正在检测 root…"; setPadding(0, 8, 0, 8) }
        root.addView(status)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("仪表盘" to { dashboard() }, "加速" to { boostPage() }, "省电" to { powerPage() },
            "清理" to { cleanPage() }, "进程" to { processPage() }, "白名单" to { whitelistPage() }
        ).forEach { (t, f) -> tabs.addView(Button(this).apply { text = t; setOnClickListener { f() } },
            LinearLayout.LayoutParams(0, -2, 1f)) }
        root.addView(tabs)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content); root.addView(scroll)
        setContentView(root)
        thread { val r = su("id"); rootOk = r.contains("uid=0")
            runOnUiThread { status.text = if (rootOk == true) "Root 已授权（KernelSU）" else "Root 未授权：请在 KernelSU 里给本应用授权，部分功能不可用"; dashboard() } }
    }

    private fun su(cmd: String): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = p.inputStream.bufferedReader().readText()
        val err = p.errorStream.bufferedReader().readText()
        p.waitFor(); (out + err).trim()
    } catch (e: Exception) { "ERROR: ${e.message}" }

    private fun async(title: String, work: () -> String) {
        status.text = "$title 执行中…"
        thread { val r = work(); runOnUiThread { status.text = "$title 完成"; toast(r.take(300)); dashboard() } }
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun confirm(msg: String, ok: () -> Unit) =
        AlertDialog.Builder(this).setTitle("确认").setMessage(msg)
            .setPositiveButton("确定") { _, _ -> ok() }.setNegativeButton("取消", null).show()
    private fun needRoot(): Boolean { if (rootOk != true) { toast("需要 root，请先在 KernelSU 授权"); return false }; return true }
    private fun clear() = content.removeAllViews()
    private fun tv(s: String, size: Float = 16f) = TextView(this).apply { text = s; textSize = size; setPadding(0, 6, 0, 6) }
    private fun btn(s: String, f: () -> Unit) = Button(this).apply { text = s; setOnClickListener { f() } }
    private fun fmt(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.2f GB".format(bytes / 1073741824.0)
        bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
        bytes >= 1L shl 10 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B" }

    private fun dashboard() {
        clear()
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val stat = StatFs(Environment.getDataDirectory().path)
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        content.addView(tv("内存：已用 ${fmt(mi.totalMem - mi.availMem)} / 共 ${fmt(mi.totalMem)}（可用 ${fmt(mi.availMem)}）"))
        content.addView(tv("存储：可用 ${fmt(stat.availableBytes)} / 共 ${fmt(stat.totalBytes)}"))
        content.addView(tv("电池：$level%"))
        content.addView(tv("温度和进程数读取中…"))
        thread {
            val temp = su("cat /sys/class/power_supply/battery/temp 2>/dev/null").toIntOrNull()?.let { it / 10.0 }
            val procs = su("ps -A | wc -l").trim()
            runOnUiThread {
                content.addView(tv("电池温度：${temp?.let { "$it°C" } ?: "未知"}"))
                content.addView(tv("运行进程数：$procs"))
                content.addView(btn("刷新") { dashboard() })
            }
        }
    }

    private fun thirdPartyPkgs(): List<String> =
        packageManager.getInstalledApplications(0)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { it.packageName }

    private fun boostPage() {
        clear(); val wl = whitelist()
        val targets = thirdPartyPkgs().filter { it !in wl }
        content.addView(tv("一键加速：将强停 ${targets.size} 个后台第三方 App\n白名单保留：微信、v2rayNG、输入法、电话短信、系统核心等 ${wl.size} 个"))
        content.addView(btn("一键加速（强停后台）") {
            if (!needRoot()) return@btn
            confirm("强停 ${targets.size} 个 App？未保存的数据可能丢失，白名单不受影响。") {
                async("加速") {
                    targets.forEach { su("am force-stop $it") }
                    "已强停 ${targets.size} 个 App"
                }
            }
        })
        content.addView(btn("深度清理内存（drop_caches）") {
            if (!needRoot()) return@btn
            confirm("清理系统页面缓存？短时间内打开 App 可能稍慢。") {
                async("深度清理") { su("sync; echo 3 > /proc/sys/vm/drop_caches"); "缓存已清理" }
            }
        })
    }

    private fun powerPage() {
        clear(); val wl = whitelist()
        content.addView(tv("省电模式", 18f))
        content.addView(btn("刷新率切到 60Hz（省电）") {
            if (needRoot()) async("刷新率") {
                su("settings put system peak_refresh_rate 60; settings put system min_refresh_rate 60"); "已切 60Hz" } })
        content.addView(btn("刷新率恢复 120Hz") {
            if (needRoot()) async("刷新率") {
                su("settings put system peak_refresh_rate 120; settings put system min_refresh_rate 120"); "已恢复 120Hz" } })
        content.addView(btn("限制后台唤醒（非白名单 App）") {
            if (!needRoot()) return@btn
            confirm("限制非白名单 App 后台运行？消息推送可能延迟，白名单不受影响。") {
                async("省电") {
                    val t = thirdPartyPkgs().filter { it !in wl }
                    t.forEach { su("cmd appops set $it RUN_IN_BACKGROUND ignore; cmd appops set $it RUN_ANY_IN_BACKGROUND ignore") }
                    "已限制 ${t.size} 个 App 后台" } } })
        content.addView(btn("解除后台限制") {
            if (needRoot()) async("省电") {
                thirdPartyPkgs().forEach { su("cmd appops set $it RUN_IN_BACKGROUND allow; cmd appops set $it RUN_ANY_IN_BACKGROUND allow") }
                "已解除" } })
        content.addView(tv("建议：在系统设置里关闭不常用 App 的自启动，可明显省电。"))
        content.addView(btn("打开系统应用设置") { startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS)) })
    }

    private fun cleanPage() {
        clear(); content.addView(tv("缓存清理：先扫描，确认后才删。只清缓存/临时文件/日志，绝不删照片、聊天记录和用户文件。"))
        val result = tv("尚未扫描"); content.addView(result)
        var scannedKb = 0L
        content.addView(btn("扫描可清缓存") {
            if (!needRoot()) return@btn
            status.text = "扫描中…"
            thread {
                val out = su("du -sk /data/data/*/cache /data/data/*/code_cache /sdcard/Android/data/*/cache /data/local/tmp /data/log 2>/dev/null | awk '{s+=\$1} END {print s}'")
                scannedKb = out.lines().lastOrNull()?.trim()?.toLongOrNull() ?: 0
                runOnUiThread { status.text = "扫描完成"; result.text = "可清缓存约 ${fmt(scannedKb * 1024)}" }
            } })
        content.addView(btn("清理缓存") {
            if (!needRoot()) return@btn
            if (scannedKb == 0L) { toast("先扫描"); return@btn }
            confirm("清理约 ${fmt(scannedKb * 1024)} 缓存？不删照片、聊天记录和用户文件。") {
                async("清理") {
                    su("rm -rf /data/data/*/cache/* /data/data/*/code_cache/* /sdcard/Android/data/*/cache/* /data/local/tmp/* /data/log/* 2>/dev/null; echo done")
                    "缓存已清理" } } })
    }

    private fun processPage() {
        clear(); content.addView(tv("进程列表（按内存占用排序，加载中…）"))
        if (!needRoot()) return
        thread {
            val lines = su("ps -A -o RSS,NAME").lines().drop(1).mapNotNull {
                val p = it.trim().split(Regex("\\s+"), 2)
                if (p.size == 2) (p[0].toLongOrNull() ?: 0L) to p[1] else null
            }.filter { it.second.contains('.') }.sortedByDescending { it.first }.take(60)
            runOnUiThread {
                clear(); content.addView(tv("进程列表（前 ${lines.size} 个）", 18f))
                lines.forEach { (rss, name) ->
                    val pkg = name.substringBefore(':')
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    row.addView(tv("$name\n${fmt(rss * 1024)}", 13f), LinearLayout.LayoutParams(0, -2, 1f))
                    row.addView(btn("强停") { confirm("强停 $pkg？") { async("强停") { su("am force-stop $pkg"); "已强停 $pkg" } } })
                    row.addView(btn("冻结") { confirm("冻结 $pkg？冻结后图标消失，可在白名单页解冻。") {
                        async("冻结") { su("pm disable-user --user 0 $pkg"); "已冻结 $pkg" } } })
                    content.addView(row)
                }
                content.addView(btn("刷新") { processPage() })
            }
        }
    }

    private fun whitelistPage() {
        clear(); content.addView(tv("白名单：勾选的 App 永不被加速/省电清理。取消勾选的已冻结 App 可点解冻。", 15f))
        val wl = whitelist()
        val apps = packageManager.getInstalledApplications(0)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .sortedBy { packageManager.getApplicationLabel(it).toString() }
        apps.forEach { app ->
            val label = packageManager.getApplicationLabel(app).toString()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val cb = CheckBox(this).apply {
                text = "$label\n${app.packageName}"; isChecked = app.packageName in wl
                setOnCheckedChangeListener { _, checked ->
                    val s = whitelist(); if (checked) s.add(app.packageName) else s.remove(app.packageName); saveWhitelist(s) } }
            row.addView(cb, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(btn("解冻") { if (needRoot()) async("解冻") { su("pm enable ${app.packageName}"); "已解冻 $label" } })
            content.addView(row)
        }
    }
}
