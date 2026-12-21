package app.iris.agent

import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.Security
import java.security.cert.Certificate
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.spec.SecretKeySpec

/** The Android Keystore does not exist on the JVM: tests get one that always holds the same key. */
internal object TestKeystore {
    fun install() {
        if (Security.getProvider(NAME) == null) Security.addProvider(OneKeyProvider())
    }

    private const val NAME = "IrisTestKeystore"

    private class OneKeyProvider : Provider(NAME, 1.0, "a fixed AES key for tests") {
        init {
            putService(object : Service(this, "KeyStore", "AndroidKeyStore", OneKey::class.java.name, null, null) {
                override fun newInstance(parameter: Any?): Any = OneKey()
            })
        }
    }

    private class OneKey : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineAliases(): Enumeration<String> = Collections.emptyEnumeration()
        override fun engineContainsAlias(alias: String) = true
        override fun engineSize() = 1
        override fun engineIsKeyEntry(alias: String) = true
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String): Date? = null
        override fun engineGetCertificateAlias(certificate: Certificate): String? = null
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<Certificate>?) = Unit
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<Certificate>?) = Unit
        override fun engineSetCertificateEntry(alias: String, certificate: Certificate) = Unit
        override fun engineDeleteEntry(alias: String) = Unit
    }
}
