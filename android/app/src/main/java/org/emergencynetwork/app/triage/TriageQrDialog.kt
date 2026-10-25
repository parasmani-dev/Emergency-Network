package org.emergencynetwork.app.triage

import android.content.*
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.emergencynetwork.app.peer.PeerEvent
import org.emergencynetwork.app.ui.NetworkUi

object TriageQrDialog {
    fun bitmap(value:String):Bitmap {
        val m=QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,640,640,mapOf(EncodeHintType.MARGIN to 4,EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        return Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888).apply{val pixels=IntArray(640*640){i->if(m[i%640,i/640])Color.BLACK else Color.WHITE};setPixels(pixels,0,640,0,0,640,640)}
    }
    fun show(c:Context,e:PeerEvent,language:Int) {
        val w=TriageWords(language);val payload=TriageWire.qr(e);val body=NetworkUi.column(c);val scroll=ScrollView(c);scroll.addView(body)
        body.addView(NetworkUi.text(c,"${w.level(e.level)}\n${e.incident}"))
        body.addView(ImageView(c).apply{setImageBitmap(bitmap(payload));adjustViewBounds=true;contentDescription=w.t("Signed triage QR","हस्ताक्षरित ट्रायेज QR","Signed triage QR")},LinearLayout.LayoutParams(-1,-2))
        NetworkUi.notice(c,body,w.t("Use an offline QR reader, then paste into Import scanned tag. For an update, import the original tag and preceding updates first. The signature proves this device observation; current status and medical credentials remain unverified.","ऑफलाइन QR रीडर से पढ़कर स्कैन टैग आयात में पेस्ट करें। बदलाव से पहले मूल टैग और पिछले बदलाव आयात करें। हस्ताक्षर डिवाइस का अवलोकन बताते हैं; वर्तमान स्थिति और चिकित्सा योग्यता अप्रमाणित हैं।","Offline QR reader se padhkar Import scanned tag mein paste karein. Update se pehle original tag aur pichhle updates import karein. Signature device ka avlokan batata hai; abhi ki sthiti aur medical yogyata anjaan hain."))
        AlertDialog.Builder(c).setTitle(w.t("Offline optical handover","ऑफलाइन QR हस्तांतरण","Offline QR handover")).setView(scroll).setNeutralButton(w.t("Copy signed tag","हस्ताक्षरित टैग कॉपी","Signed tag copy")){_,_->(c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Anonymous triage tag",payload))}.setPositiveButton(w.t("Done","पूरा","Ho gaya"),null).show()
    }
}
