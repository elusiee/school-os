package com.empuci.schoolmgt.core.security

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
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
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * Minimal iOS Keychain helper (Generic Password, accessible after first unlock, device-only).
 * Stores sensitive session tokens and offline attendance payloads instead of plaintext NSUserDefaults.
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosKeychainStore {
    private const val SERVICE = "com.empuci.schoolmgt.secure"

    fun write(account: String, value: String): Boolean {
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return false
        val serviceRef = CFBridgingRetain(SERVICE)
        val accountRef = CFBridgingRetain(account)
        val dataRef = CFBridgingRetain(data)
        try {
            val query = CFDictionaryCreateMutable(
                null, 3, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
            ) ?: return false
            try {
                CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
                CFDictionaryAddValue(query, kSecAttrService, serviceRef)
                CFDictionaryAddValue(query, kSecAttrAccount, accountRef)

                val update = CFDictionaryCreateMutable(
                    null, 2, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
                ) ?: return false
                try {
                    CFDictionaryAddValue(update, kSecValueData, dataRef)
                    CFDictionaryAddValue(update, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                    val status = SecItemUpdate(query, update)
                    if (status == errSecSuccess) return true
                    if (status != errSecItemNotFound) return false

                    val addQuery = CFDictionaryCreateMutable(
                        null, 5, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
                    ) ?: return false
                    try {
                        CFDictionaryAddValue(addQuery, kSecClass, kSecClassGenericPassword)
                        CFDictionaryAddValue(addQuery, kSecAttrService, serviceRef)
                        CFDictionaryAddValue(addQuery, kSecAttrAccount, accountRef)
                        CFDictionaryAddValue(addQuery, kSecValueData, dataRef)
                        CFDictionaryAddValue(addQuery, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                        return SecItemAdd(addQuery, null) == errSecSuccess
                    } finally {
                        CFRelease(addQuery)
                    }
                } finally {
                    CFRelease(update)
                }
            } finally {
                CFRelease(query)
            }
        } finally {
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
            CFBridgingRelease(dataRef)
        }
    }

    fun read(account: String): String? = memScoped {
        val serviceRef = CFBridgingRetain(SERVICE)
        val accountRef = CFBridgingRetain(account)
        try {
            val query = CFDictionaryCreateMutable(
                null, 5, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
            ) ?: return null
            try {
                CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
                CFDictionaryAddValue(query, kSecAttrService, serviceRef)
                CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
                CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
                CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)

                val result = alloc<CFTypeRefVar>()
                val status = SecItemCopyMatching(query, result.ptr)
                if (status != errSecSuccess) return null
                val data = CFBridgingRelease(result.value) as? NSData ?: return null
                return NSString.create(data = data, encoding = NSUTF8StringEncoding) as? String
            } finally {
                CFRelease(query)
            }
        } finally {
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
        }
    }

    fun delete(account: String) {
        val serviceRef = CFBridgingRetain(SERVICE)
        val accountRef = CFBridgingRetain(account)
        try {
            val query = CFDictionaryCreateMutable(
                null, 3, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
            ) ?: return
            try {
                CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
                CFDictionaryAddValue(query, kSecAttrService, serviceRef)
                CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
                SecItemDelete(query)
            } finally {
                CFRelease(query)
            }
        } finally {
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
        }
    }
}
