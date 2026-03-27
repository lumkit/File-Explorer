package io.github.lumkit.explorer.common.util

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Callback
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

object MacOsSecurityScopedBookmarks {
    private const val NS_MODAL_RESPONSE_OK = 1L
    private const val BOOKMARK_CREATION_WITH_SECURITY_SCOPE = 2048L
    private const val BOOKMARK_RESOLUTION_WITH_SECURITY_SCOPE = 1024L
    private val activeUrls = ConcurrentHashMap<String, Pointer>()

    init {
        Runtime.getRuntime().addShutdownHook(
            Thread {
                activeUrls.values.forEach { url ->
                    ObjC.sendVoid(url, "stopAccessingSecurityScopedResource")
                }
                activeUrls.clear()
            },
        )
    }

    data class AccessResult(
        val granted: Boolean,
        val bookmarkBase64: String? = null,
        val resolvedPath: String? = null,
        val errorMessage: String? = null,
    )

    fun ensureDirectoryAccess(
        targetPath: String,
        dialogTitle: String,
        existingBookmarkBase64: String?,
    ): AccessResult {
        if (!isMacOs()) {
            return AccessResult(granted = File(targetPath).canRead(), resolvedPath = targetPath)
        }
        if (hasActiveAccess(targetPath)) {
            return AccessResult(granted = true, resolvedPath = targetPath)
        }

        existingBookmarkBase64
            ?.takeIf { it.isNotBlank() }
            ?.let { bookmark ->
                val restored = restoreAccess(bookmark)
                if (restored.granted && sameDirectory(restored.resolvedPath, targetPath)) {
                    return restored
                }
            }

        return requestAccess(targetPath, dialogTitle)
    }

    private fun requestAccess(
        targetPath: String,
        dialogTitle: String,
    ): AccessResult = ObjC.runOnMainThread {
        ObjC.autoreleasePool {
            val targetDirectory = File(targetPath)
            val panel = ObjC.sendPointer(ObjC.classRef("NSOpenPanel"), "openPanel")
                ?: return@autoreleasePool AccessResult(false, errorMessage = "无法创建目录授权面板")

            ObjC.activateApp()
            ObjC.sendVoid(panel, "setCanChooseDirectories:", true)
            ObjC.sendVoid(panel, "setCanChooseFiles:", false)
            ObjC.sendVoid(panel, "setAllowsMultipleSelection:", false)
            ObjC.sendVoid(panel, "setCanCreateDirectories:", false)
            ObjC.sendVoid(panel, "setPrompt:", ObjC.nsString(dialogTitle))

            val panelDirectoryPath = targetDirectory.parentFile?.absolutePath ?: targetDirectory.absolutePath
            val targetUrl = ObjC.fileUrl(panelDirectoryPath)
            if (targetUrl != null) {
                ObjC.sendVoid(panel, "setDirectoryURL:", targetUrl)
            }

            val response = ObjC.sendLong(panel, "runModal")
            if (response != NS_MODAL_RESPONSE_OK) {
                return@autoreleasePool AccessResult(false, errorMessage = "用户取消授权")
            }

            val selectedUrl = ObjC.sendPointer(panel, "URL")
                ?: return@autoreleasePool AccessResult(false, errorMessage = "未选择目录")
            val selectedPath = ObjC.nsStringToString(ObjC.sendPointer(selectedUrl, "path"))
                ?: return@autoreleasePool AccessResult(false, errorMessage = "无法解析授权目录")

            if (!sameDirectory(selectedPath, targetPath)) {
                return@autoreleasePool AccessResult(false, errorMessage = "请选择目标目录后再继续")
            }

            val started = ObjC.sendBoolean(selectedUrl, "startAccessingSecurityScopedResource")
            val errorRef = PointerByReference()
            val bookmarkData = ObjC.sendPointer(
                selectedUrl,
                "bookmarkDataWithOptions:includingResourceValuesForKeys:relativeToURL:error:",
                BOOKMARK_CREATION_WITH_SECURITY_SCOPE,
                Pointer.NULL,
                Pointer.NULL,
                errorRef,
            )
            if (bookmarkData == null) {
                if (started) {
                    ObjC.sendVoid(selectedUrl, "stopAccessingSecurityScopedResource")
                }
                return@autoreleasePool AccessResult(
                    granted = false,
                    errorMessage = ObjC.errorDescription(errorRef.value) ?: "无法创建授权书签",
                )
            }
            val bookmarkBase64 = ObjC.nsStringToString(
                ObjC.sendPointer(bookmarkData, "base64EncodedStringWithOptions:", 0L),
            ) ?: return@autoreleasePool AccessResult(false, errorMessage = "无法编码授权书签")

            if (started) {
                activeUrls[targetPath] = selectedUrl
            }

            AccessResult(
                granted = true,
                bookmarkBase64 = bookmarkBase64,
                resolvedPath = selectedPath,
            )
        }
    }

    private fun restoreAccess(
        bookmarkBase64: String,
    ): AccessResult = ObjC.autoreleasePool {
        val nsBookmark = ObjC.nsString(bookmarkBase64)
        val nsData = ObjC.sendPointer(
            ObjC.sendPointer(ObjC.classRef("NSData"), "alloc"),
            "initWithBase64EncodedString:options:",
            nsBookmark,
            0L,
        ) ?: return@autoreleasePool AccessResult(false, errorMessage = "无法解析授权书签")

        val stale = Memory(1).apply { setByte(0, 0) }
        val errorRef = PointerByReference()
        val resolvedUrl = ObjC.sendPointer(
            ObjC.classRef("NSURL"),
            "URLByResolvingBookmarkData:options:relativeToURL:bookmarkDataIsStale:error:",
            nsData,
            BOOKMARK_RESOLUTION_WITH_SECURITY_SCOPE,
            Pointer.NULL,
            stale,
            errorRef,
        ) ?: return@autoreleasePool AccessResult(
            false,
            errorMessage = ObjC.errorDescription(errorRef.value) ?: "无法恢复授权书签",
        )

        val resolvedPath = ObjC.nsStringToString(ObjC.sendPointer(resolvedUrl, "path"))
            ?: return@autoreleasePool AccessResult(false, errorMessage = "无法恢复授权目录")
        val started = ObjC.sendBoolean(resolvedUrl, "startAccessingSecurityScopedResource")
        if (started) {
            activeUrls[resolvedPath] = resolvedUrl
        }
        AccessResult(
            granted = started,
            resolvedPath = resolvedPath,
            errorMessage = if (started) null else "无法恢复目录访问权限",
        )
    }

    private fun hasActiveAccess(targetPath: String): Boolean {
        return activeUrls.keys.any { sameDirectory(it, targetPath) }
    }

    private fun sameDirectory(left: String?, right: String): Boolean {
        if (left.isNullOrBlank()) return false
        return runCatching { File(left).canonicalFile == File(right).canonicalFile }.getOrDefault(false)
    }

    private fun isMacOs(): Boolean = System.getProperty("os.name").contains("Mac", ignoreCase = true)

    private object ObjC {
        private val objcLib = NativeLibrary.getInstance("/usr/lib/libobjc.A.dylib")
        private val appKit = NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
        @Suppress("unused")
        private val foundation = NativeLibrary.getInstance("/System/Library/Frameworks/Foundation.framework/Foundation")
        private val dispatchLib = NativeLibrary.getInstance("/usr/lib/system/libdispatch.dylib")
        private val objcMsgSend: Function = objcLib.getFunction("objc_msgSend")
        private val objcGetClass: Function = objcLib.getFunction("objc_getClass")
        private val selRegisterName: Function = objcLib.getFunction("sel_registerName")
        private val dispatchSyncF: Function = dispatchLib.getFunction("dispatch_sync_f")
        private val dispatchMainQueue: Pointer = dispatchLib.getGlobalVariableAddress("_dispatch_main_q")

        fun classRef(name: String): Pointer {
            return objcGetClass.invoke(Pointer::class.java, arrayOf<Any>(name)) as Pointer
        }

        fun nsString(value: String): Pointer {
            val bytes = value.toByteArray(Charsets.UTF_8)
            val cString = Memory((bytes.size + 1).toLong()).apply {
                write(0, bytes, 0, bytes.size)
                setByte(bytes.size.toLong(), 0)
            }
            return sendPointer(classRef("NSString"), "stringWithUTF8String:", cString)
                ?: error("无法创建 NSString")
        }

        fun nsStringToString(value: Pointer?): String? {
            if (value == null || Pointer.nativeValue(value) == 0L) return null
            val utf8Pointer = sendPointer(value, "UTF8String") ?: return null
            return utf8Pointer.getString(0, Charsets.UTF_8.name())
        }

        fun fileUrl(path: String): Pointer? {
            return sendPointer(classRef("NSURL"), "fileURLWithPath:", nsString(path))
        }

        fun activateApp() {
            val app = sendPointer(classRef("NSApplication"), "sharedApplication") ?: return
            sendVoid(app, "activateIgnoringOtherApps:", true)
        }

        fun isMainThread(): Boolean {
            return sendBoolean(classRef("NSThread"), "isMainThread")
        }

        fun errorDescription(errorPointer: Pointer?): String? {
            if (errorPointer == null || Pointer.nativeValue(errorPointer) == 0L) return null
            return nsStringToString(sendPointer(errorPointer, "localizedDescription"))
        }

        fun sendPointer(receiver: Pointer?, selector: String, vararg args: Any?): Pointer? {
            val result = objcMsgSend.invoke(Pointer::class.java, buildArgs(receiver, selector, args))
            return result as? Pointer
        }

        fun sendLong(receiver: Pointer?, selector: String, vararg args: Any?): Long {
            val result = objcMsgSend.invoke(Long::class.java, buildArgs(receiver, selector, args))
            return when (result) {
                is Long -> result
                is Number -> result.toLong()
                else -> 0L
            }
        }

        fun sendBoolean(receiver: Pointer?, selector: String, vararg args: Any?): Boolean {
            val result = objcMsgSend.invoke(Int::class.java, buildArgs(receiver, selector, args))
            return when (result) {
                is Int -> result != 0
                is Number -> result.toInt() != 0
                else -> false
            }
        }

        fun sendVoid(receiver: Pointer?, selector: String, vararg args: Any?) {
            objcMsgSend.invokeVoid(buildArgs(receiver, selector, args))
        }

        inline fun <T> autoreleasePool(block: () -> T): T {
            val pool = sendPointer(sendPointer(classRef("NSAutoreleasePool"), "alloc"), "init")
            return try {
                block()
            } finally {
                if (pool != null) {
                    sendVoid(pool, "drain")
                }
            }
        }

        fun <T> runOnMainThread(block: () -> T): T {
            if (isMainThread()) {
                return block()
            }
            val resultRef = AtomicReference<T>()
            val errorRef = AtomicReference<Throwable?>()
            val callback = DispatchCallback {
                try {
                    resultRef.set(block())
                } catch (throwable: Throwable) {
                    errorRef.set(throwable)
                }
            }
            dispatchSyncF.invokeVoid(arrayOf(dispatchMainQueue, Pointer.NULL, callback))
            errorRef.get()?.let { throw it }
            return resultRef.get()
        }

        private fun buildArgs(receiver: Pointer?, selector: String, args: Array<out Any?>): Array<Any?> {
            return arrayOf(receiver, selectorRef(selector), *args)
        }

        private fun selectorRef(name: String): Pointer {
            return selRegisterName.invoke(Pointer::class.java, arrayOf<Any>(name)) as Pointer
        }
    }

    private fun interface DispatchCallback : Callback {
        fun invoke(context: Pointer?)
    }
}
