package org.emergencynetwork.app.peer

import java.io.*
import java.security.*
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec

/** Fresh proof of key possession on this socket, never a rescue event or human credential. */
object LinkHandshake {
    data class Identity(val actor: String, val sessionId: String, val liveMap: Boolean = false)
    // Older phones treat the capability prefix as opaque. The signed nonce retains 192 random bits.
    private val livePrefix = "ENLMAP01".toByteArray(Charsets.US_ASCII)
    private data class Hello(val outgoing: Boolean, val nonce: ByteArray, val key: ByteArray)
    private fun encode(h: Hello): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { out ->
            out.writeUTF("EN-LINK-5"); out.writeBoolean(h.outgoing); out.write(h.nonce)
            out.writeInt(h.key.size); out.write(h.key)
        }
    }.toByteArray()
    fun exchange(input: DataInputStream, output: DataOutputStream, signer: PeerSigner, outgoing: Boolean, channelBinding:ByteArray=byteArrayOf(), liveMap: Boolean = false): Identity {
        require(channelBinding.isEmpty()||channelBinding.size==32)
        val local = Hello(outgoing, ByteArray(32).also { SecureRandom().nextBytes(it); if (liveMap) livePrefix.copyInto(it) }, signer.publicKey)
        output.write(encode(local)); output.flush()
        require(input.readUTF() == "EN-LINK-5") { "Update every phone to the same mesh version" }
        val direction = input.readBoolean()
        require(direction != outgoing) { "Invalid socket direction" }
        val nonce = ByteArray(32); input.readFully(nonce)
        val size = input.readInt(); require(size in 1..256)
        val encodedKey = ByteArray(size); input.readFully(encodedKey)
        val remote = Hello(direction, nonce, encodedKey)
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encodedKey))
        require(key is ECPublicKey && key.params.curve.field.fieldSize == 256)
        val actor = fingerprint(encodedKey); require(actor != signer.actor)
        val transcript = "EN-LINK-PROOF-5".toByteArray(Charsets.US_ASCII) +
            (if (outgoing) encode(local) + encode(remote) else encode(remote) + encode(local)) +
            (if(channelBinding.isEmpty())byteArrayOf()else "EN-WIFI-TLS-BIND-1".toByteArray(Charsets.US_ASCII)+channelBinding)
        val proof = signer.signTransport(transcript)
        output.writeInt(proof.size); output.write(proof); output.flush()
        val proofSize = input.readInt(); require(proofSize in 1..128)
        val signature = ByteArray(proofSize); input.readFully(signature)
        require(Signature.getInstance("SHA256withECDSA").run {
            initVerify(key); update(transcript); verify(signature)
        }) { "Peer did not prove possession of its device key" }
        return Identity(actor, fingerprint(transcript), liveMap && nonce.take(livePrefix.size) == livePrefix.toList())
    }
    fun preferIncoming(localActor: String, remoteActor: String): Boolean {
        require(localActor != remoteActor)
        return localActor < remoteActor
    }
}
