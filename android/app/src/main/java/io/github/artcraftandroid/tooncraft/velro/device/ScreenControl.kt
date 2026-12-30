package io.github.artcraftandroid.tooncraft.velro.device

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCall

/**
 * خدمة الوصول لأدومي: قراءة الشاشة والضغط والكتابة والتمرير، كما في موزاييك. اختيارية تماماً:
 * لا تعمل إلا إذا فعّلها المستخدم بنفسه من إعدادات الوصول في النظام. لا تقرأ الحقول المخفية (كلمات
 * المرور) ولا تحفظ ما تقرأ.
 */
class AdomiAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    companion object {
        @Volatile var instance: AdomiAccessibilityService? = null
    }
}

object ScreenControl {
    val enabled get() = AdomiAccessibilityService.instance != null

    fun run(call: ToolCall): DeviceTools.Result {
        val svc = AdomiAccessibilityService.instance
            ?: return DeviceTools.Result(false, "خدمة الوصول لأدومي غير مفعلة. فعّلها من «صلاحيات أدومي» ← التحكم بالشاشة")
        val root = svc.rootInActiveWindow
        return when (call.name) {
            "screen.read" -> {
                if (root == null) return DeviceTools.Result(false, "لا أستطيع قراءة هذه الشاشة")
                val lines = ArrayList<String>()
                collect(root, lines, 0)
                DeviceTools.Result(true, "الشاشة (${root.packageName}):\n" + lines.take(80).joinToString("\n"))
            }
            "screen.click" -> {
                val t = call.args.joinToString(" ")
                val node = root?.let { find(it, t) } ?: return DeviceTools.Result(false, "لم أجد «$t» على الشاشة")
                var n: AccessibilityNodeInfo? = node
                while (n != null && !n.isClickable) n = n.parent
                val ok = n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                DeviceTools.Result(ok, if (ok) "ضغطت «$t»" else "«$t» غير قابل للضغط")
            }
            "screen.type" -> {
                val t = call.args.joinToString(" ")
                val field = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: root?.let { firstEditable(it) }
                    ?: return DeviceTools.Result(false, "لا يوجد حقل كتابة ظاهر")
                if (field.isPassword) return DeviceTools.Result(false, "لا أكتب في حقول كلمات المرور")
                val ok = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t)
                })
                DeviceTools.Result(ok, if (ok) "كتبت النص" else "رفض الحقل الكتابة")
            }
            "screen.scroll" -> {
                val down = call.args.getOrNull(0)?.lowercase() != "up"
                val node = root?.let { scrollable(it) } ?: return DeviceTools.Result(false, "لا شيء قابل للتمرير")
                val ok = node.performAction(if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                DeviceTools.Result(ok, if (ok) "مرّرت" else "تعذر التمرير")
            }
            "screen.back" -> DeviceTools.Result(svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK), "رجوع")
            "screen.home" -> DeviceTools.Result(svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME), "الشاشة الرئيسية")
            else -> DeviceTools.Result(false, "أمر غير معروف")
        }
    }

    private fun collect(n: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (depth > 30 || out.size > 200) return
        if (!n.isPassword) {
            val t = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) out.add((if (n.isClickable) "[زر] " else if (n.isEditable) "[حقل] " else "") + t.take(120))
        }
        for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, out, depth + 1) }
    }

    private fun find(n: AccessibilityNodeInfo, t: String): AccessibilityNodeInfo? {
        n.findAccessibilityNodeInfosByText(t)?.firstOrNull { it.isVisibleToUser }?.let { return it }
        return null
    }

    private fun firstEditable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) n.getChild(i)?.let { firstEditable(it)?.let { e -> return e } }
        return null
    }

    private fun scrollable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) n.getChild(i)?.let { scrollable(it)?.let { e -> return e } }
        return null
    }
}
