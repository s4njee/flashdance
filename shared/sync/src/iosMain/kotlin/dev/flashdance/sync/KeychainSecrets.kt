package dev.flashdance.sync

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** The password in the keychain, for this device only, and readable while the app syncs in the background. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainSecrets : Secrets {
    /** Lends the keychain a dictionary with what names the password, and what [more] adds. */
    private fun <T> asking(
        more: (CFMutableDictionaryRef?) -> Unit = {},
        block: (CFMutableDictionaryRef?) -> T,
    ): T {
        val query =
            CFDictionaryCreateMutable(
                null,
                0,
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )
        CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
        query.add(kSecAttrService, SERVICE)
        more(query)
        return block(query).also { CFRelease(query) }
    }

    private fun CFMutableDictionaryRef?.add(
        key: CFTypeRef?,
        value: Any,
    ) {
        val lent = CFBridgingRetain(value)
        CFDictionaryAddValue(this, key, lent)
        CFRelease(lent)
    }

    override suspend fun get(): String? =
        asking({ CFDictionaryAddValue(it, kSecReturnData, kCFBooleanTrue) }) { query ->
            memScoped {
                val found = alloc<CFTypeRefVar>()
                if (SecItemCopyMatching(query, found.ptr) != errSecSuccess) return@memScoped null
                val data = CFBridgingRelease(found.value) as? NSData ?: return@memScoped null
                NSString.create(data, NSUTF8StringEncoding)?.toString()
            }
        }

    override suspend fun put(secret: String) {
        remove()
        val data = NSString.create(string = secret).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        asking({
            it.add(kSecValueData, data)
            CFDictionaryAddValue(it, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        }) { SecItemAdd(it, null) }
    }

    override suspend fun remove() {
        asking { SecItemDelete(it) }
    }

    private companion object {
        const val SERVICE = "dev.flashdance.sync"
    }
}
