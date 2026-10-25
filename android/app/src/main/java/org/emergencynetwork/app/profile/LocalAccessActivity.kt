package org.emergencynetwork.app.profile

import android.app.*
import android.content.*
import android.os.*
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/** Uses Android's existing device credential; never stores an app password or claims real-world identity. */
object LocalAccess {
    private var installed=false
    private var started=0
    private val main=Handler(Looper.getMainLooper())
    var unlocked=false
    var authenticating=false
    val lockListeners=mutableSetOf<()->Unit>()
    fun required(c:Context)=c.getSharedPreferences("local_access",Context.MODE_PRIVATE).getBoolean("require_device_lock",false)
    fun configure(c:Context,required:Boolean) {
        check(c.getSharedPreferences("local_access",Context.MODE_PRIVATE).edit().putBoolean("require_device_lock",required).commit())
        unlocked=!required
    }
    fun scheduleLock(){main.postDelayed({if(started==0 && !authenticating){unlocked=false;lockListeners.toList().forEach{it()}}},600)}
    fun install(app:Application) {
        if(installed)return;installed=true
        app.registerActivityLifecycleCallbacks(object:Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a:Activity){started++}
            override fun onActivityStopped(a:Activity){started--;scheduleLock()}
            override fun onActivityCreated(a:Activity,b:Bundle?){}
            override fun onActivityResumed(a:Activity){}
            override fun onActivityPaused(a:Activity){}
            override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
            override fun onActivityDestroyed(a:Activity){}
        })
    }
}

open class LocalAccessActivity:AppCompatActivity() {
    private var gate:AlertDialog?=null
    private var authenticated:((Boolean)->Unit)?=null
    private var cancellation:CancellationSignal?=null
    override fun onCreate(state:Bundle?){LocalAccess.install(application);super.onCreate(state);updatePrivacy()}
    fun updatePrivacy() {
        if(LocalAccess.required(this))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    override fun onResume(){super.onResume()
        findViewById<android.view.View>(android.R.id.content)?.visibility=if(LocalAccess.required(this) && !LocalAccess.unlocked) android.view.View.INVISIBLE else android.view.View.VISIBLE
        if(LocalAccess.required(this) && !LocalAccess.unlocked && !LocalAccess.authenticating)showGate()
    }
    override fun onStop(){if(LocalAccess.required(this))findViewById<android.view.View>(android.R.id.content)?.visibility=android.view.View.INVISIBLE;super.onStop()}
    private fun showGate() {
        if(gate?.isShowing==true || isFinishing)return
        val hi=resources.configuration.locales[0].language=="hi"
        gate=AlertDialog.Builder(this).setTitle(if(hi)"ऐप अनलॉक करें" else "Unlock Emergency Network")
            .setMessage(if(hi)"प्रोफ़ाइल और रिपोर्ट खोलने के लिए फ़ोन का स्क्रीन लॉक इस्तेमाल करें।" else "Use this phone's screen lock to access profiles and reports.")
            .setCancelable(false).setPositiveButton(if(hi)"अनलॉक" else "Unlock",null)
            .setNegativeButton(if(hi)"बंद करें" else "Close"){_,_->finishAffinity()}.create()
        gate!!.setOnShowListener{gate!!.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{authenticate {ok->if(ok){gate?.dismiss();gate=null;onLocalUnlock()} }}}
        gate!!.show()
        authenticate{ok->if(ok){gate?.dismiss();gate=null;onLocalUnlock()}}
    }
    fun authenticate(callback:(Boolean)->Unit) {
        if(LocalAccess.authenticating)return
        val keyguard=getSystemService(KeyguardManager::class.java)
        if(!keyguard.isDeviceSecure){callback(false);return}
        authenticated=callback;LocalAccess.authenticating=true
        if(Build.VERSION.SDK_INT>=30) {
            val prompt=android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Emergency Network").setSubtitle("Unlock with this phone's screen lock")
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build()
            val signal=CancellationSignal();cancellation=signal
            try {prompt.authenticate(signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){completeAuthentication(true)}
                override fun onAuthenticationError(code:Int,message:CharSequence){completeAuthentication(false)}
            })}catch(_:Exception){completeAuthentication(false)}
        } else {
            @Suppress("DEPRECATION")
            val intent=keyguard.createConfirmDeviceCredentialIntent("Emergency Network","Confirm this phone's screen lock")
            if(intent==null){completeAuthentication(false);return}
            try {@Suppress("DEPRECATION") startActivityForResult(intent,704)}catch(_:Exception){completeAuthentication(false)}
        }
    }
    private fun completeAuthentication(success:Boolean) {
        LocalAccess.authenticating=false;LocalAccess.unlocked=success;cancellation=null;LocalAccess.scheduleLock()
        if(success){findViewById<android.view.View>(android.R.id.content)?.visibility=android.view.View.VISIBLE;gate?.dismiss();gate=null}
        if(!success && LocalAccess.required(this)) {
            findViewById<android.view.View>(android.R.id.content)?.visibility=android.view.View.INVISIBLE
            LocalAccess.lockListeners.toList().forEach{it()}
            Handler(Looper.getMainLooper()).post{if(!isDestroyed && !LocalAccess.unlocked)showGate()}
        }
        val done=authenticated;authenticated=null;if(!isDestroyed)done?.invoke(success)
    }

    @Deprecated("Platform credential result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==704)completeAuthentication(resultCode==RESULT_OK)
    }
    protected open fun onLocalUnlock(){}
    override fun onDestroy(){cancellation?.cancel();cancellation=null;gate?.dismiss();gate=null;super.onDestroy()}
}
