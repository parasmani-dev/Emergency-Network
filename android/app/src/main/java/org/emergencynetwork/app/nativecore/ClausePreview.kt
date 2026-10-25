package org.emergencynetwork.app.nativecore

import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executor

/** Debounced actual JNI analysis, with cancellation and stale-result protection. */
object ClausePreview {
    fun bind(input:EditText,output:TextView,executor:Executor,directory:File,hi:Boolean):()->Unit {
        val handler=Handler(Looper.getMainLooper());var active=true;var generation=0;var pending:Runnable?=null
        val empty=if(hi)"लिखते समय अर्थ यहाँ दिखेगा।" else "Your interpreted clauses will appear here as you type."
        output.text=empty
        val watcher=object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
            override fun afterTextChanged(value:Editable?) {
                val raw=value.toString();val version=++generation;pending?.let{handler.removeCallbacks(it)}
                if(raw.isBlank()){output.text=empty;return}
                output.text=if(hi)"अर्थ समझ रहे हैं…" else "Interpreting…"
                val job=Runnable {
                    if(active)runCatching{executor.execute{
                        val text=runCatching{ClausePresentation.format(NativeCore.analyze(raw,directory),hi)}.getOrElse{if(hi)"अर्थ उपलब्ध नहीं — स्पष्ट करें।" else "Interpretation unavailable — please clarify."}
                        handler.post{if(active&&generation==version&&input.text.toString()==raw)output.text=text}
                    }}.onFailure{if(active)output.text=if(hi)"अर्थ उपलब्ध नहीं।" else "Interpretation unavailable."}
                };pending=job;handler.postDelayed(job,300)
            }
        }
        input.addTextChangedListener(watcher)
        return {active=false;generation++;pending?.let{handler.removeCallbacks(it)};input.removeTextChangedListener(watcher)}
    }
}
