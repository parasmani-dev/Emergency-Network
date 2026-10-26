package org.emergencynetwork.app.wifi

import java.net.Socket
import java.security.*
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import javax.net.ssl.*
import org.emergencynetwork.app.peer.fingerprint

/** Device certificates are TOFU, not public CAs. No application data until proof and code approval. */
object WifiTls {
    fun context(actor:String,alias:String="emergency-peer-v1"):SSLContext {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        require(fingerprint(store.getCertificate(alias).publicKey.encoded)==actor)
        // Conscrypt signs prehashed ECDSA digests. Existing report keys deliberately allow SHA256 only.
        // Keep that identity unchanged; a dedicated TLS key permits NONE and is bound into its signed proof.
        val tlsAlias="$alias-wifi-tls-v1"
        synchronized(WifiTls){if(!store.containsAlias(tlsAlias))KeyPairGenerator.getInstance("EC","AndroidKeyStore").apply{
            initialize(KeyGenParameterSpec.Builder(tlsAlias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256).build())
        }.generateKeyPair()}
        val cert=store.getCertificate(tlsAlias) as X509Certificate
        val privateKey=store.getKey(tlsAlias,null) as PrivateKey
        val manager=object:X509ExtendedKeyManager(){
            override fun getClientAliases(t:String?,i:Array<out java.security.Principal>?)=if(t=="EC")arrayOf("device")else null
            override fun getServerAliases(t:String?,i:Array<out java.security.Principal>?)=if(t=="EC")arrayOf("device")else null
            override fun chooseClientAlias(t:Array<out String>?,i:Array<out java.security.Principal>?,s:Socket?)=if(t?.any{it.startsWith("EC")}==true)"device"else null
            override fun chooseServerAlias(t:String?,i:Array<out java.security.Principal>?,s:Socket?)=if(t?.startsWith("EC")==true)"device"else null
            override fun chooseEngineClientAlias(t:Array<out String>?,i:Array<out java.security.Principal>?,e:SSLEngine?)=if(t?.any{it.startsWith("EC")}==true)"device"else null
            override fun chooseEngineServerAlias(t:String?,i:Array<out java.security.Principal>?,e:SSLEngine?)=if(t?.startsWith("EC")==true)"device"else null
            override fun getCertificateChain(a:String?)=if(a=="device")arrayOf(cert)else null
            override fun getPrivateKey(a:String?)=if(a=="device")privateKey else null
        }
        val trust=object:X509TrustManager {
            override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
            private fun shape(chain:Array<out X509Certificate>?){require(chain!=null&&chain.size==1);require(chain[0].publicKey is java.security.interfaces.ECPublicKey && (chain[0].publicKey as java.security.interfaces.ECPublicKey).params.curve.field.fieldSize==256)}
            override fun checkClientTrusted(c:Array<out X509Certificate>?,a:String?)=shape(c)
            override fun checkServerTrusted(c:Array<out X509Certificate>?,a:String?)=shape(c)
        }
        return SSLContext.getInstance("TLS").apply{init(arrayOf(manager),arrayOf(trust),SecureRandom())}
    }
    fun peerActor(socket:SSLSocket)=fingerprint((socket.session.peerCertificates.single() as X509Certificate).publicKey.encoded)
    fun binding(socket:SSLSocket,outgoing:Boolean):ByteArray {
        val local=(socket.session.localCertificates.single() as X509Certificate).publicKey.encoded
        val remote=(socket.session.peerCertificates.single() as X509Certificate).publicKey.encoded
        val pair=if(outgoing)listOf(local,remote)else listOf(remote,local)
        val bytes=ByteArrayOutputStream().also{b->DataOutputStream(b).use{d->d.writeUTF("EN-WIFI-CHANNEL-1");pair.forEach{d.writeInt(it.size);d.write(it)}}}.toByteArray()
        return MessageDigest.getInstance("SHA-256").digest(bytes)
    }
}
