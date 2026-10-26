package org.emergencynetwork.app.authority

import android.content.*
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.profile.LocalAccess
import org.emergencynetwork.app.peer.PeerSession
import java.io.File
import java.util.concurrent.Executor

/** User-reviewed Android share sheet, never automatic upload or a claim of official receipt. */
object ReportHandoff {
    fun show(activity:LocalAccessActivity,session:PeerSession?,worker:Executor){
        if(session==null || (LocalAccess.required(activity)&&!LocalAccess.unlocked))return
        val snapshot=session.snapshot()
        val count=snapshot.count{it.kind=="REPORT"}
        AlertDialog.Builder(activity).setTitle("Share $count reports with officials")
            .setMessage("Create a ZIP with a readable report summary, camps/advisories and original signed history. This includes sensitive locations and health information, profiles and arrival evidence. Select only an intended official or relief organisation. Reports are unverified claims. Sharing does not mean an official received or accepted them. The last connected relay phone can export all reports it has received; internet is only needed by the chosen sending app.")
            .setNegativeButton("Cancel",null).setPositiveButton("Review and choose recipient"){_,_->
                worker.execute {
                    runCatching {
                        val dir=File(activity.cacheDir,"official-handoff").apply{mkdirs()}
                        dir.listFiles()?.filter{it.isFile}?.sortedByDescending{it.lastModified()}?.drop(7)?.forEach{it.delete()}
                        val file=File.createTempFile("emergency-reports-",".zip",dir)
                        val keys=AuthorityStore(activity).keys()
                        file.outputStream().use{ReliefExport.write(it,snapshot,keys,System.currentTimeMillis())}
                        FileProvider.getUriForFile(activity,"${activity.packageName}.handoff",file)
                    }.onSuccess{uri->activity.runOnUiThread{if(!activity.isDestroyed && (!LocalAccess.required(activity)||LocalAccess.unlocked)){
                        val send=Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri)
                            .putExtra(Intent.EXTRA_SUBJECT,"Emergency community reports — requires official review")
                            .putExtra(Intent.EXTRA_TEXT,"Community-reported needs and camps, with signed evidence. Source claims and locations require verification. Please acknowledge receipt directly.")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply{clipData=ClipData.newRawUri("Emergency reports",uri)}
                        runCatching{activity.startActivity(Intent.createChooser(send,"Send to an official / relief organisation"))}.onFailure{Toast.makeText(activity,"No sharing app available. Use Command → Export to save the ZIP.",Toast.LENGTH_LONG).show()}
                    }}}.onFailure{activity.runOnUiThread{if(!activity.isDestroyed)Toast.makeText(activity,"Could not prepare report export. Saved history is retained.",Toast.LENGTH_LONG).show()}}
                }
            }.show()
    }
}
