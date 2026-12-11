package com.orailnoor.privateagent

import android.content.Intent
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.EventChannel
import android.graphics.PixelFormat
import android.graphics.Color
import android.view.Gravity
import android.view.WindowManager
import android.view.View
import android.widget.Button
import android.net.Uri

class MainActivity : FlutterActivity() {
    private val CHANNEL = "com.privateagent/accessibility"
    private val EVENT_CHANNEL = "com.privateagent/accessibility_events"
    private var eventSink: EventChannel.EventSink? = null
    private var overlayView: View? = null
    private val FILES_CHANNEL = "com.privateagent/files"
    private val PICK_FILE_REQUEST = 4711
    private var pendingFileResult: MethodChannel.Result? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL).setStreamHandler(
            object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    eventSink = events
                    AgentAccessibilityService.eventListener = { eventMap ->
                        runOnUiThread {
                            eventSink?.success(eventMap)
                        }
                    }
                }

                override fun onCancel(arguments: Any?) {
                    eventSink = null
                    AgentAccessibilityService.eventListener = null
                }
            }
        )

        registerAccessibilityChannel(flutterEngine, this)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, FILES_CHANNEL)
            .setMethodCallHandler { call, result ->
                if (call.method == "pickFile") {
                    if (pendingFileResult != null) {
                        result.error("BUSY", "File picker is already open", null)
                        return@setMethodCallHandler
                    }
                    pendingFileResult = result
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    try {
                        startActivityForResult(intent, PICK_FILE_REQUEST)
                    } catch (e: Exception) {
                        pendingFileResult = null
                        result.error("PICK_FAILED", e.message, null)
                    }
                } else {
                    result.notImplemented()
                }
            }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_FILE_REQUEST) return
        val result = pendingFileResult
        pendingFileResult = null
        if (result == null) return
        val uri = data?.data
        if (resultCode != android.app.Activity.RESULT_OK || uri == null) {
            result.success(null)
            return
        }
        Thread {
            try {
                var name = "file"
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        name = cursor.getString(idx) ?: "file"
                    }
                }
                val safe = name.replace(Regex("[^A-Za-z0-9._\\-]"), "_")
                val out = java.io.File(cacheDir, "picked_" + System.currentTimeMillis() + "_" + safe)
                contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                runOnUiThread {
                    result.success(mapOf("path" to out.absolutePath, "name" to name))
                }
            } catch (e: Exception) {
                runOnUiThread { result.error("READ_FAILED", e.message, null) }
            }
        }.start()
    }

    companion object {
        fun registerAccessibilityChannel(flutterEngine: FlutterEngine, context: android.content.Context) {
            MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.privateagent/accessibility")
                .setMethodCallHandler { call, result ->
                    android.util.Log.d("PrivateAgentKotlin", "Received method call: ${call.method}")
                    when (call.method) {
                        "ping" -> result.success(true)

                        "logToNative" -> {
                            val msg = call.argument<String>("message") ?: ""
                            android.util.Log.d("PrivateAgentDart", msg)
                            result.success(true)
                        }

                        "isServiceRunning" -> {
                            result.success(AgentAccessibilityService.isRunning())
                        }

                        "checkOverlayPermission" -> {
                            result.success(Settings.canDrawOverlays(context))
                        }

                        "requestOverlayPermission" -> {
                            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                            result.success(true)
                        }

                        "showMacroOverlay" -> {
                            // Macro overlay requires an Activity context, so we just ignore or return error if called from background
                            result.error("NOT_SUPPORTED", "Macro overlay not supported from background", null)
                        }

                        "hideMacroOverlay" -> {
                            result.success(true)
                        }

                        "openAccessibilitySettings" -> {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                            result.success(true)
                        }

                        "dumpScreen" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                val nodes = service.dumpScreen()
                                result.success(nodes)
                            }
                        }

                        "takeScreenshot" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                    service.takeScreenshot { base64 ->
                                        if (base64 != null) {
                                            result.success(base64)
                                        } else {
                                            result.error("SCREENSHOT_FAILED", "Failed to capture screenshot", null)
                                        }
                                    }
                                } else {
                                    result.error("UNSUPPORTED_VERSION", "Screenshot requires Android 11 (API 30) or higher", null)
                                }
                            }
                        }

                        "clickByText" -> {
                            val text = call.argument<String>("text") ?: ""
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.clickByText(text))
                            }
                        }

                        "clickAt" -> {
                            val x = call.argument<Double>("x")?.toFloat() ?: 0f
                            val y = call.argument<Double>("y")?.toFloat() ?: 0f
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.clickAtCoordinates(x, y))
                            }
                        }

                        "typeText" -> {
                            val text = call.argument<String>("text") ?: ""
                            val hint = call.argument<String>("fieldHint")
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.typeText(text, hint))
                            }
                        }

                        "pressEnter" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.pressEnter())
                            }
                        }

                        "scroll" -> {
                            val direction = call.argument<String>("direction") ?: "down"
                            val target = call.argument<String>("target")
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.scroll(direction, target))
                            }
                        }

                        "showToast" -> {
                            val message = call.argument<String>("message") ?: ""
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                            result.success(true)
                        }

                        "swipe" -> {
                            val startX = call.argument<Double>("startX")?.toFloat() ?: 0f
                            val startY = call.argument<Double>("startY")?.toFloat() ?: 0f
                            val endX = call.argument<Double>("endX")?.toFloat() ?: 0f
                            val endY = call.argument<Double>("endY")?.toFloat() ?: 0f
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.swipe(startX, startY, endX, endY))
                            }
                        }

                        "drawPath" -> {
                            val pts = call.argument<List<Double>>("points")
                            val duration = (call.argument<Number>("durationMs") ?: 1500).toLong()
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else if (pts == null) {
                                result.success(false)
                            } else {
                                result.success(service.drawPath(pts.map { it.toFloat() }, duration))
                            }
                        }

                        "getDeviceInfo" -> {
                            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                            val total = stat.blockCountLong * stat.blockSizeLong
                            val free = stat.availableBlocksLong * stat.blockSizeLong
                            val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                            val mi = android.app.ActivityManager.MemoryInfo()
                            am.getMemoryInfo(mi)
                            val dm = android.util.DisplayMetrics()
                            val wm = context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager
                            @Suppress("DEPRECATION")
                            wm.defaultDisplay.getRealMetrics(dm)
                            var thermal = -1
                            var powerSave = false
                            try {
                                val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                                powerSave = pm.isPowerSaveMode
                                if (android.os.Build.VERSION.SDK_INT >= 29) {
                                    thermal = pm.currentThermalStatus
                                }
                            } catch (e: Exception) {
                                // غير مدعوم على هذا الجهاز
                            }
                            var wifi = false
                            try {
                                val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                                val net = cm.activeNetwork
                                val caps = if (net != null) cm.getNetworkCapabilities(net) else null
                                wifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
                            } catch (e: Exception) {
                                // لا توجد صلاحية قراءة حالة الشبكة
                            }
                            result.success(
                                mapOf(
                                    "storageTotal" to total,
                                    "storageFree" to free,
                                    "ramTotal" to mi.totalMem,
                                    "ramAvailable" to mi.availMem,
                                    "lowMemory" to mi.lowMemory,
                                    "screenWidth" to dm.widthPixels,
                                    "screenHeight" to dm.heightPixels,
                                    "thermalStatus" to thermal,
                                    "powerSave" to powerSave,
                                    "isWifi" to wifi,
                                    "sdkInt" to android.os.Build.VERSION.SDK_INT,
                                    "abis" to android.os.Build.SUPPORTED_ABIS.toList()
                                )
                            )
                        }

                        "extractVideoFrames" -> {
                            val path = call.argument<String>("path") ?: ""
                            val count = (call.argument<Number>("count") ?: 4).toInt()
                            val maxSide = (call.argument<Number>("maxSide") ?: 512).toInt()
                            Thread {
                                try {
                                    val retriever = android.media.MediaMetadataRetriever()
                                    retriever.setDataSource(path)
                                    val durationMs = (retriever.extractMetadata(
                                        android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                                    ) ?: "0").toLong()
                                    val frames = ArrayList<Map<String, Any>>()
                                    val dir = java.io.File(context.cacheDir, "video_frames")
                                    dir.mkdirs()
                                    for (i in 0 until count) {
                                        val tMs = if (count == 1) durationMs / 2
                                        else (durationMs * (i + 0.5) / count).toLong()
                                        val bmp = retriever.getFrameAtTime(
                                            tMs * 1000,
                                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                                        ) ?: continue
                                        val scale = maxSide.toFloat() / Math.max(bmp.width, bmp.height)
                                        val scaled = if (scale < 1f) {
                                            android.graphics.Bitmap.createScaledBitmap(
                                                bmp,
                                                (bmp.width * scale).toInt(),
                                                (bmp.height * scale).toInt(),
                                                true
                                            )
                                        } else bmp
                                        val f = java.io.File(
                                            dir,
                                            "frame_" + System.currentTimeMillis() + "_" + i + ".jpg"
                                        )
                                        java.io.FileOutputStream(f).use {
                                            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
                                        }
                                        if (scaled !== bmp) scaled.recycle()
                                        bmp.recycle()
                                        frames.add(mapOf("path" to f.absolutePath, "timeMs" to tMs))
                                    }
                                    retriever.release()
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        result.success(mapOf("durationMs" to durationMs, "frames" to frames))
                                    }
                                } catch (e: Exception) {
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        result.error("VIDEO_FAILED", e.message, null)
                                    }
                                }
                            }.start()
                        }

                        "llamaStart" -> {
                            val model = call.argument<String>("modelPath") ?: ""
                            val mmproj = call.argument<String>("mmprojPath")
                            val ctxSize = (call.argument<Number>("contextSize") ?: 4096).toInt()
                            val threads = (call.argument<Number>("threads") ?: 4).toInt()
                            val port = (call.argument<Number>("port") ?: 8080).toInt()
                            val error = LlamaServer.start(
                                context, model, mmproj, ctxSize, threads, port
                            )
                            result.success(error)
                        }

                        "llamaStop" -> {
                            LlamaServer.stop()
                            result.success(true)
                        }

                        "llamaStatus" -> {
                            result.success(
                                mapOf(
                                    "running" to LlamaServer.isRunning(),
                                    "binary" to LlamaServer.binaryFile(context).exists(),
                                    "log" to LlamaServer.lastLog()
                                )
                            )
                        }

                        "pressBack" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.pressBack())
                            }
                        }

                        "pressHome" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.pressHome())
                            }
                        }

                        "openNotifications" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.openNotifications())
                            }
                        }

                        "getCurrentPackage" -> {
                            val service = AgentAccessibilityService.instance
                            if (service == null) {
                                result.error("SERVICE_NOT_RUNNING", "Accessibility service is not running", null)
                            } else {
                                result.success(service.getCurrentPackage())
                            }
                        }

                        else -> result.notImplemented()
                    }
                }
        }
    }
}

class BackgroundEngineReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        val engine = io.flutter.embedding.engine.FlutterEngineCache
            .getInstance()
            .get("myCachedEngine")
        if (engine == null) {
            android.util.Log.e("PrivateAgent", "Background engine myCachedEngine was not found")
            return
        }

        android.util.Log.d(
            "PrivateAgent",
            "Registering accessibility channel on myCachedEngine " +
                "(engine=${System.identityHashCode(engine)}, " +
                "dartExecuting=${engine.dartExecutor.isExecutingDart})"
        )
        MainActivity.registerAccessibilityChannel(engine, context.applicationContext)
    }
}
