package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.net.*
import java.security.*
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.*

class WifiChannelBindingTest {
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private fun pair(left:ByteArray,right:ByteArray):Pair<Boolean,Boolean>{
        val a=signer();val b=signer();val executor=Executors.newSingleThreadExecutor()
        ServerSocket(0,1,InetAddress.getLoopbackAddress()).use{server->
            val future=executor.submit<Boolean>{server.accept().use{s->s.soTimeout=3000;runCatching{LinkHandshake.exchange(DataInputStream(s.inputStream),DataOutputStream(s.outputStream),a,false,left)}.isSuccess}}
            try{val other=Socket(InetAddress.getLoopbackAddress(),server.localPort).use{s->s.soTimeout=3000;runCatching{LinkHandshake.exchange(DataInputStream(s.inputStream),DataOutputStream(s.outputStream),b,true,right)}.isSuccess};return future.get(5,TimeUnit.SECONDS) to other}finally{executor.shutdownNow()}
        }
    }
    @Test fun sameTlsChannelBindingAuthenticatesBothApplicationKeys(){assertEquals(true to true,pair(ByteArray(32){7},ByteArray(32){7}))}
    @Test fun mismatchedOrMissingBindingCannotReuseAValidApplicationProof(){assertEquals(false to false,pair(ByteArray(32){7},ByteArray(32){8}));assertEquals(false to false,pair(ByteArray(32){7},byteArrayOf()))}
}
