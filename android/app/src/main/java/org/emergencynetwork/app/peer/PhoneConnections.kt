package org.emergencynetwork.app.peer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.*
import android.companion.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.widget.*
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.ui.NetworkUi

/** User-initiated Android system discovery/pairing; never disables the app's credential gate. */
@SuppressLint("MissingPermission")
class PhoneConnections(
    private val activity:LocalAccessActivity,
    private val ready:()->Boolean,
    private val start:(Boolean)->Boolean,
    private val network:()->BluetoothPeers?,
    private val stop:()->Unit,
    private val status:(String)->Unit,
    private val remembered:RememberedPhones
) {
    private enum class Next { NONE, START, FIND, VISIBLE, CONNECT }
    private var next=Next.NONE
    private var selected:BluetoothDevice?=null
    private var external=false
    private var pairing=false
    private var pickerLaunched=false
    private var pickerGeneration=0
    private var destroyed=false
    private var dialog:AlertDialog?=null
    private var phoneList:LinearLayout?=null
    private var receivedAssociation:String?=null
    private val main=Handler(Looper.getMainLooper())
    private val adapter get()=activity.getSystemService(BluetoothManager::class.java)?.adapter
    private fun t(en:String,hi:String)=NetworkUi.words(activity,en,hi)
    private fun say(message:String){if(!destroyed){status(message);Toast.makeText(activity,message,Toast.LENGTH_LONG).show()}}
    private fun unlocked()=!LocalAccess.required(activity) || LocalAccess.unlocked
    private fun permissions()=if(Build.VERSION.SDK_INT>=31)arrayOf(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_ADVERTISE) else emptyArray()
    private val permission=activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        external=false
        if(grants.values.all{it})resume() else {next=Next.NONE;say(t("Allow Nearby devices to connect phones. Reports still work locally.","फ़ोन जोड़ने के लिए आस-पास की डिवाइस की अनुमति दें। स्थानीय रिपोर्ट चलती रहेंगी।"))}
    }
    private val enable=activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        external=false
        if(result.resultCode==Activity.RESULT_OK)resume() else {next=Next.NONE;say(t("Bluetooth was not enabled. Tap a connection option to try again.","ब्लूटूथ चालू नहीं हुआ। फिर जुड़ने का विकल्प चुनें।"))}
    }
    private val visible=activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        external=false
        if(result.resultCode>0){next=Next.START;resume();say(t("This phone is visible for ${result.resultCode} seconds. On the other phone tap Find nearby phones.","यह फ़ोन ${result.resultCode} सेकंड दिखाई देगा। दूसरे फ़ोन पर पास के फ़ोन खोजें दबाएँ।"))}
        else {next=Next.NONE;say(t("Visibility was declined. You can still connect to a previously paired phone.","दिखाई देने की अनुमति नहीं मिली। पहले पेयर किए फ़ोन से जुड़ सकते हैं।"))}
    }
    private val picker=activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        external=false;pickerLaunched=false
        if(result.resultCode==Activity.RESULT_OK) {
            @Suppress("DEPRECATION") val device=result.data?.getParcelableExtra<BluetoothDevice>(CompanionDeviceManager.EXTRA_DEVICE)
            if(device!=null)choose(device)
            else if(Build.VERSION.SDK_INT>=33) {
                val info=result.data?.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION,AssociationInfo::class.java)
                val address=info?.deviceMacAddress?.toString()
                if(address!=null)choose(adapter!!.getRemoteDevice(address)) else if(selected!=null)resume() else {next=Next.NONE;say(t("No phone selected. Try Find nearby phones again.","फ़ोन नहीं चुना गया। फिर खोजें।"))}
            } else {next=Next.NONE;say(t("No phone selected.","फ़ोन नहीं चुना गया।"))}
        } else {next=Next.NONE;selected=null;say(t("Phone search canceled.","फ़ोन खोजना रद्द हुआ।"))}
    }
    private val bondReceiver=object:BroadcastReceiver(){override fun onReceive(c:Context?,intent:Intent?) {
        if(intent?.action==BluetoothAdapter.ACTION_STATE_CHANGED) {
            when(intent.getIntExtra(BluetoothAdapter.EXTRA_STATE,BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_OFF -> {stop();status(t("Bluetooth is off. Choose a connection option to turn it on again.","ब्लूटूथ बंद है। फिर चालू करने के लिए जुड़ने का विकल्प चुनें।"));refresh()}
                BluetoothAdapter.STATE_ON -> {resume();refresh()}
            }
            return
        }
        if(intent?.action!=BluetoothDevice.ACTION_BOND_STATE_CHANGED)return
        @Suppress("DEPRECATION") val device=intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?:return
        if(next!=Next.CONNECT || device.address!=selected?.address)return
        when(intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,BluetoothDevice.ERROR)) {
            BluetoothDevice.BOND_BONDED -> {pairing=false;main.removeCallbacks(pairTimeout);next=Next.CONNECT;resume()}
            BluetoothDevice.BOND_NONE -> {if(pairing){pairing=false;main.removeCallbacks(pairTimeout);next=Next.NONE;say(t("Pairing was declined or failed. Tap this phone to retry and compare the Android pairing code.","पेयरिंग अस्वीकार हुई या विफल है। फिर फ़ोन चुनें और एंड्रॉइड कोड मिलाएँ।"))}}
        }
    }}
    private val pairTimeout=Runnable {pairing=false;next=Next.NONE;selected=null;receivedAssociation=null;say(t("Pairing timed out. Confirm the pairing code on both phones, then try again.","पेयरिंग का समय पूरा हुआ। दोनों फ़ोन पर कोड की पुष्टि करके फिर कोशिश करें।"))}
    init {
        val filter=IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED).apply{addAction(BluetoothAdapter.ACTION_STATE_CHANGED)}
        if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(bondReceiver,filter,Context.RECEIVER_EXPORTED) else activity.registerReceiver(bondReceiver,filter)
    }
    fun show() {
        if(destroyed)return
        if(dialog?.isShowing==true){refresh();return}
        val body=NetworkUi.column(activity).apply{setPadding(NetworkUi.dp(activity,16),0,NetworkUi.dp(activity,16),0)}
        NetworkUi.notice(activity,body,t("Keep both apps open. On one phone choose Find nearby phones; on the other choose Make this phone visible. Android may ask to pair. Selecting a phone permits sharing all saved group reports; its verified device key is remembered for reconnects.","दोनों ऐप खुले रखें। एक फ़ोन पर पास के फ़ोन खोजें और दूसरे पर यह फ़ोन दिखाई दे चुनें। एंड्रॉइड पेयरिंग पूछ सकता है। केवल अनुमति वाले फ़ोन समूह रिपोर्ट पाएँगे।"))
        NetworkUi.button(activity,body,t("Find nearby phones","पास के फ़ोन खोजें"),true){begin(Next.FIND)}
        NetworkUi.button(activity,body,t("Make this phone visible","यह फ़ोन दिखाई दे")){begin(Next.VISIBLE)}
        NetworkUi.button(activity,body,t("Start / reconnect approved phones","शुरू करें / अनुमत फ़ोन फिर जोड़ें")){begin(Next.START)}
        phoneList=NetworkUi.column(activity);body.addView(phoneList)
        val advanced=NetworkUi.disclosure(activity,body,t("More options","अन्य विकल्प"))
        NetworkUi.button(activity,advanced,t("Android Bluetooth settings (fallback)","एंड्रॉइड ब्लूटूथ सेटिंग्स (वैकल्पिक)")){activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))}
        NetworkUi.button(activity,advanced,t("Stop sharing","साझाकरण बंद करें")){next=Next.NONE;selected=null;stop();refresh()}
        dialog=AlertDialog.Builder(activity).setTitle(t("Connect phones","फ़ोन जोड़ें")).setView(ScrollView(activity).apply{addView(body)}).setPositiveButton(t("Done","हो गया"),null).create()
        dialog!!.setOnDismissListener{dialog=null;phoneList=null};dialog!!.show();refresh()
    }
    fun refresh() {
        val list=phoneList?:return;list.removeAllViews()
        if(permissions().any{activity.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED}) {
            list.addView(NetworkUi.text(activity,t("Tap an option above to allow Nearby devices.","आस-पास की डिवाइस की अनुमति के लिए ऊपर विकल्प चुनें।"),14f));return
        }
        val bluetooth=adapter
        if(bluetooth==null){list.addView(NetworkUi.text(activity,t("Bluetooth is unavailable on this device.","इस डिवाइस में ब्लूटूथ उपलब्ध नहीं है।")));return}
        if(!bluetooth.isEnabled){list.addView(NetworkUi.text(activity,t("Bluetooth is off. Choose a connection option to turn it on.","ब्लूटूथ बंद है। चालू करने के लिए ऊपर विकल्प चुनें।")));return}
        val saved=runCatching{remembered.snapshot()}.getOrElse{say(it.message?:"Remembered phones unavailable");emptyList()}
        val bonded=bluetooth.bondedDevices.sortedBy{it.name?:it.address}
        val states=network()?.peersList().orEmpty().associateBy{it.address}
        list.addView(NetworkUi.text(activity,t("Approved & paired phones","अनुमत और पेयर किए फ़ोन"),18f))
        if(saved.isEmpty() && bonded.isEmpty())list.addView(NetworkUi.text(activity,t("No phones yet. Use Find nearby phones above.","अभी कोई फ़ोन नहीं। ऊपर पास के फ़ोन खोजें चुनें।"),14f))
        (saved.map{it.address}+bonded.map{it.address}).distinct().take(32).forEach{address ->
            val device=bluetooth.getRemoteDevice(address);val known=saved.firstOrNull{it.address==address};val state=states[address]
            val name=known?.name?:device.name?:t("Paired device","पेयर की गई डिवाइस")
            val connected=state?.state==PeerLinkState.CONNECTED
            val row=NetworkUi.card(activity,list)
            row.addView(NetworkUi.text(activity,"$name · "+when(state?.state){PeerLinkState.CONNECTED->t("Connected","जुड़ा है");PeerLinkState.CONNECTING->t("Connecting…","जुड़ रहा है…");PeerLinkState.RECONNECTING->t("Retry scheduled","फिर जुड़ने का प्रयास");else->if(known!=null)t("Approved","अनुमत") else t("Not yet approved for sharing","साझा करने की अनुमति बाकी")},14f))
            if(!connected)NetworkUi.button(activity,row,if(known!=null)t("Reconnect","फिर जोड़ें") else t("Connect & share reports","जोड़ें और रिपोर्ट साझा करें")){choose(device)}
            if(known!=null)NetworkUi.button(activity,row,t("Forget this phone","इस फ़ोन को भूलें")){
                AlertDialog.Builder(activity).setMessage(t("Stop direct sharing and remove this saved key? Reports already shared cannot be recalled.","सीधा साझाकरण बंद करके कुंजी हटाएँ? पहले भेजी रिपोर्ट वापस नहीं आएँगी।"))
                    .setPositiveButton(t("Forget","भूलें")){_,_->network()?.forget(address);remembered.forget(address);runCatching{activity.getSystemService(CompanionDeviceManager::class.java)?.disassociate(address)};refresh()}.setNegativeButton(t("Cancel","रद्द"),null).show()
            }
        }
    }
    private fun begin(action:Next) {next=action;selected=null;resume()}
    private fun choose(device:BluetoothDevice) {
        if(destroyed)return
        if(receivedAssociation==device.address && next==Next.CONNECT)return
        receivedAssociation=device.address;selected=device;next=Next.CONNECT;resume()
    }
    fun resume() {
        if(destroyed || external || next==Next.NONE)return
        if(!ready() || !unlocked()){status(t("Unlock and finish your profile to continue connecting.","जुड़ना जारी रखने के लिए अनलॉक करके प्रोफ़ाइल पूरी करें।"));return}
        val missing=permissions().filter{activity.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED}
        if(missing.isNotEmpty()){external=true;permission.launch(missing.toTypedArray());return}
        val bluetooth=adapter?:run{next=Next.NONE;say(t("This device has no Bluetooth adapter.","इस डिवाइस में ब्लूटूथ नहीं है।"));return}
        if(!bluetooth.isEnabled && next!=Next.VISIBLE){external=true;enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));return}
        try {
            when(next) {
                Next.VISIBLE -> {next=Next.NONE;external=true;visible.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,180))}
                Next.START -> {next=Next.NONE;start(true);refresh()}
                Next.FIND -> {
                    if(!start(false))return
                    if((network()?.count()?:0)>0){next=Next.NONE;say(t("Already connected. To add another phone without interrupting this group, tap Make this phone visible here and Find nearby phones on the new phone.","पहले से जुड़ा है। समूह चालू रखते हुए नया फ़ोन जोड़ने के लिए यहाँ यह फ़ोन दिखाई दे और नए फ़ोन पर पास के फ़ोन खोजें चुनें।"));return}
                    next=Next.NONE;find()
                }
                Next.CONNECT -> {
                    val device=selected?:run{next=Next.NONE;return}
                    if(device.bondState!=BluetoothDevice.BOND_BONDED) {
                        if(!pairing){pairing=true;main.postDelayed(pairTimeout,60000);if(device.bondState!=BluetoothDevice.BOND_BONDING)require(device.createBond()){t("Android could not start pairing. Try again.","एंड्रॉइड पेयरिंग शुरू नहीं कर पाया। फिर कोशिश करें।")};say(t("Confirm the Android pairing code on both phones. Connection continues automatically.","दोनों फ़ोन पर एंड्रॉइड कोड की पुष्टि करें। कनेक्शन अपने आप जारी होगा।"))}
                        return
                    }
                    if(!start(false))return
                    next=Next.NONE;receivedAssociation=null;network()?.connect(device);refresh()
                }
                else -> Unit
            }
        } catch(e:Exception){external=false;pairing=false;next=Next.NONE;say(e.message?:t("Connection setup failed; try again.","जुड़ने की तैयारी विफल; फिर कोशिश करें।"))}
    }
    private fun find() {
        val manager=activity.getSystemService(CompanionDeviceManager::class.java)
        if(manager==null || !activity.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)){say(t("This Android build has no nearby-device picker. Use a paired phone below or More options → Bluetooth settings.","इस एंड्रॉइड में पास की डिवाइस चुनने की सुविधा नहीं है। नीचे पेयर फ़ोन या अन्य विकल्प की सेटिंग्स इस्तेमाल करें।"));return}
        val generation=++pickerGeneration;pickerLaunched=false;receivedAssociation=null
        status(t("Searching. On the other phone tap Make this phone visible. Android may require Location services for its picker; no GPS permission is requested here.","खोज जारी। दूसरे फ़ोन पर यह फ़ोन दिखाई दे चुनें। एंड्रॉइड चयन में स्थान सेवा माँग सकता है; यहाँ GPS की अनुमति नहीं माँगी जाती।"))
        val request=AssociationRequest.Builder().addDeviceFilter(BluetoothDeviceFilter.Builder().build()).setSingleDevice(false).build()
        external=true
        manager.associate(request,object:CompanionDeviceManager.Callback(){
            private fun launch(sender:IntentSender){if(destroyed || generation!=pickerGeneration || pickerLaunched)return;pickerLaunched=true;picker.launch(IntentSenderRequest.Builder(sender).build())}
            @Deprecated("Compatibility callback for Android 8–12") override fun onDeviceFound(chooserLauncher:IntentSender){launch(chooserLauncher)}
            override fun onAssociationPending(intentSender:IntentSender){launch(intentSender)}
            override fun onFailure(error:CharSequence?){if(!destroyed && generation==pickerGeneration){external=false;pickerLaunched=false;say(t("No connection made. Make the other phone visible, check Bluetooth and Android Location services, then retry.","कनेक्शन नहीं हुआ। दूसरा फ़ोन दिखाई दे, ब्लूटूथ और एंड्रॉइड स्थान सेवा जाँचकर फिर कोशिश करें।"))}}
        },main)
    }
    fun close(){destroyed=true;pickerGeneration++;main.removeCallbacksAndMessages(null);dialog?.dismiss();runCatching{activity.unregisterReceiver(bondReceiver)}}
}
