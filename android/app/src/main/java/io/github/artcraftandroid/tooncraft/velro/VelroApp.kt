package io.github.artcraftandroid.tooncraft.velro

import android.app.Application

/** تهيئة الخدمات المستقلة عن الشاشات (الأخطاء، المهام، أدومي) قبل أي نشاط. */
class VelroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorCenter.init(this)
        AdomiPrefs.init(this)
        AdomiMemory.init(this)
        ChatStore.init(this)
        TaskCenter.init(this)
        io.github.artcraftandroid.tooncraft.velro.production.ProductionStore.init(this)
        AdomiEngine.init(this)
        io.github.artcraftandroid.tooncraft.velro.remote.TelegramBridge.init(this)
        ErrorCenter.op("بدأ التطبيق")
    }
}
