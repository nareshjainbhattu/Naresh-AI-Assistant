package com.naresh.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.*
import java.text.Normalizer
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var list: ListView
    private val apps = mutableListOf<AppEntry>()
    private var speech: SpeechRecognizer? = null
    data class AppEntry(val label: String, val packageName: String)
    private var visibleApps: List<AppEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11,18,32)
        window.navigationBarColor = android.graphics.Color.rgb(11,18,32)
        buildUi()
        loadApps()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
    }

    private fun buildUi() {
        val bg = 0xFF0B1220.toInt()
        val panel = 0xFF19283E.toInt()
        val mint = 0xFF75E2B7.toInt()
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(20,24,20,16); setBackgroundColor(bg) }
        val title = TextView(this).apply { text="Naresh AI Assistant"; textSize=23f; setTextColor(-1); gravity=Gravity.CENTER_VERTICAL }
        val sub = TextView(this).apply { text="किसी भी इंस्टॉल ऐप का नाम किसी भी समर्थित भाषा में बोलो या लिखो"; textSize=14f; setTextColor(0xFFB5C3D5.toInt()); setPadding(0,8,0,18) }
        input = EditText(this).apply { hint="जैसे: Blinkit खोलो / ओपन ब्लिंकिट / Open Blinkit"; setSingleLine(true); textSize=16f; setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); setPadding(14,12,14,12); setBackgroundColor(panel) }
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val go=Button(this).apply { text="खोलो"; setOnClickListener { handle(input.text.toString()) } }
        val mic=Button(this).apply { text="🎙 बोलो"; setOnClickListener { listen() } }
        row.addView(go,LinearLayout.LayoutParams(0,-2,1f)); row.addView(mic,LinearLayout.LayoutParams(0,-2,1f))
        status=TextView(this).apply { text="इंस्टॉल ऐप्स खोजे जा रहे हैं…"; setTextColor(mint); textSize=13f; setPadding(0,12,0,8) }
        val search=EditText(this).apply { hint="ऐप सूची फ़िल्टर करें"; setSingleLine(true); setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); addTextChangedListener(SimpleWatcher { showApps(it) }) }
        list=ListView(this).apply { dividerHeight=1; setOnItemClickListener { _,_,pos,_ -> visibleApps.getOrNull(pos)?.let { launch(it) } } }
        layout.addView(title); layout.addView(sub); layout.addView(input,LinearLayout.LayoutParams(-1,-2)); layout.addView(row); layout.addView(status); layout.addView(search,LinearLayout.LayoutParams(-1,-2)); layout.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(layout)
    }

    override fun onResume() { super.onResume(); if (::list.isInitialized) loadApps() }

    private fun loadApps() {
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved=packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        apps.clear()
        resolved.mapNotNull { ri ->
            val label=ri.loadLabel(packageManager)?.toString()?.trim()
            val pkg=ri.activityInfo?.packageName
            if(label.isNullOrBlank() || pkg.isNullOrBlank() || pkg==packageName) null else AppEntry(label,pkg)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }.let { apps.addAll(it) }
        status.text="फोन में ${apps.size} लॉन्च होने वाले ऐप मिले। नाम बोलो या सूची से चुनो।"
        showApps("")
    }

    private fun norm(s:String): String = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFKC)
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    // Basic Devanagari transliteration lets Hindi-script app names match English Play Store labels.
    private fun latinize(s: String): String {
        val consonants = mapOf('क' to "k",'ख' to "kh",'ग' to "g",'घ' to "gh",'ङ' to "n",'च' to "ch",'छ' to "chh",'ज' to "j",'झ' to "jh",'ञ' to "n",'ट' to "t",'ठ' to "th",'ड' to "d",'ढ' to "dh",'ण' to "n",'त' to "t",'थ' to "th",'द' to "d",'ध' to "dh",'न' to "n",'प' to "p",'फ' to "ph",'ब' to "b",'भ' to "bh",'म' to "m",'य' to "y",'र' to "r",'ल' to "l",'व' to "v",'श' to "sh",'ष' to "sh",'स' to "s",'ह' to "h",'ळ' to "l")
        val vowels = mapOf('ा' to "a",'ि' to "i",'ी' to "i",'ु' to "u",'ू' to "u",'ृ' to "ri",'े' to "e",'ै' to "ai",'ो' to "o",'ौ' to "au",'ं' to "n",'ँ' to "n",'ः' to "h")
        val independent = mapOf('अ' to "a",'आ' to "a",'इ' to "i",'ई' to "i",'उ' to "u",'ऊ' to "u",'ऋ' to "ri",'ए' to "e",'ऐ' to "ai",'ओ' to "o",'औ' to "au")
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c in consonants -> {
                    out.append(consonants[c])
                    val next = s.getOrNull(i+1)
                    if (next == '्') i++ else if (next != null && next in vowels) { out.append(vowels[next]); i++ } else if (next != null && next in independent) { out.append(independent[next]); i++ } else if (next == null || next !in " \t\\n,./-") out.append('a')
                }
                c in vowels -> out.append(vowels[c])
                c in independent -> out.append(independent[c])
                c == '्' || c == '़' -> {}
                else -> out.append(c)
            }
            i++
        }
        return norm(out.toString())
    }

    private fun forms(s: String): Set<String> = setOf(norm(s), latinize(norm(s))).filter { it.isNotBlank() }.toSet()

    private fun showApps(q:String) {
        val queryForms=forms(q)
        visibleApps=if(q.isBlank()) apps else apps.filter { app ->
            val appForms=forms(app.label) + forms(app.packageName.substringAfterLast('.'))
            queryForms.any { query -> appForms.any { candidate -> candidate.contains(query) || query.contains(candidate) } }
        }
        list.adapter=ArrayAdapter(this, android.R.layout.simple_list_item_1, visibleApps.map { it.label })
    }

    private fun commandName(command: String): String {
        var q = " $command "
        val fillers = listOf("खोल दो","खोलो","खोलना","खोल","ओपन करो","ओपन","चालू करो","चालू","चलाओ","लॉन्च करो","open","please","launch","start","run","app","application","कर दो","करना","प्लीज","कृपया","मुझे")
        fillers.sortedByDescending { it.length }.forEach { word ->
            q = q.replace(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])"), " ")
        }
        return norm(q)
    }

    private fun handle(command:String) {
        if (handleMediaRequest(command)) return
        val q = commandName(command)
        if (q.isBlank()) { status.text = "ऐप का नाम बोलो या लिखो।"; return }
        val qForms=forms(q)
        val best = apps.firstOrNull { app -> qForms.any { it in forms(app.label) || it in forms(app.packageName) } }
            ?: apps.firstOrNull { app -> qForms.any { qf -> forms(app.label).any { af -> af.contains(qf) || qf.contains(af) } } }
            ?: apps.map { it to similarity(latinize(q), latinize(it.label)) }.filter { it.second >= 0.62 }.maxByOrNull { it.second }?.first
        if (best != null) launch(best)
        else { status.text = "‘$q’ से ऐप नहीं मिला। नीचे पूरी ऐप सूची में से चुनें या अंग्रेज़ी नाम लिखें।"; showApps("") }
    }


    // Understand requests to play a named song in YouTube, rather than merely opening YouTube.
    private fun handleMediaRequest(command: String): Boolean {
        val raw = norm(command)
        val hasYouTube = raw.contains("youtube") || raw.contains("यूट्यूब") || raw.contains("यु ट्यूब")
        val hasPlayIntent = listOf("चलाओ","चला दो","बजा दो","प्ले","play","चलाना","सुनना","सुनाओ","गाना").any { raw.contains(it) }
        if (!hasYouTube || !hasPlayIntent) return false
        // Extract a dynamic song title from natural Hindi/Hinglish commands, regardless of word order.
        var query = raw
        query = query.replace(Regex("^(मुझे\\s+)?"), "")
        query = query.replace(Regex("\\b(youtube|यूट्यूब|यु\\s*ट्यूब)\\b\\s*(पर|में)?"), " ")
        query = query.replace(Regex("\\b(गाना|सॉन्ग|song)\\b"), " ")
        query = query.replace(Regex("(चलाओ|चला\\s*दो|बजा\\s*दो|प्ले\\s*करो|play|सुनाओ|सुनना\\s*है|चलाना\\s*है)"), " ")
        query = norm(query)
        if (query.isBlank()) {
            status.text = "कौन सा गाना चलाना है? गाने का नाम बोलो या लिखो।"
            return true
        }
        try {
            val url = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query)
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
            intent.setPackage("com.google.android.youtube")
            startActivity(intent)
            status.text = "YouTube पर '$query' खोज रहा हूँ… सही गाना चुनकर चलाओ।"
        } catch (e: Exception) {
            try {
                val url = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query)
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                status.text = "YouTube पर '$query' खोज रहा हूँ…"
            } catch (ex: Exception) {
                status.text = "YouTube नहीं खुल पाया। कृपया YouTube इंस्टॉल या अपडेट करें।"
            }
        }
        return true
    }

    private fun similarity(a:String,b:String):Double {
        if(a.isBlank()||b.isBlank()) return 0.0
        val aa=a.replace(" ",""); val bb=b.replace(" ","")
        var prev=IntArray(bb.length+1){it}
        for(i in aa.indices){ val cur=IntArray(bb.length+1); cur[0]=i+1; for(j in bb.indices){ val cost=if(aa[i]==bb[j])0 else 1; cur[j+1]=minOf(cur[j]+1,prev[j+1]+1,prev[j]+cost) }; prev=cur }
        return 1.0-prev[bb.length].toDouble()/maxOf(aa.length,bb.length,1)
    }

    private fun launch(app:AppEntry) {
        val intent=packageManager.getLaunchIntentForPackage(app.packageName)
        if(intent!=null) try { startActivity(intent); status.text="${app.label} खोल रहा हूँ…" }
        catch(e:Exception){ status.text="${app.label} नहीं खुल पाया: ${e.localizedMessage}" }
        else status.text="${app.label} का launch activity उपलब्ध नहीं है।"
    }

    private fun listen() {
        if(!SpeechRecognizer.isRecognitionAvailable(this)){ status.text="इस फोन में speech recognition सेवा उपलब्ध नहीं है।"; return }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41);return}
        speech?.destroy(); speech=SpeechRecognizer.createSpeechRecognizer(this)
        speech?.setRecognitionListener(object: android.speech.RecognitionListener {
            override fun onReadyForSpeech(p:Bundle?) { status.text="सुन रहा हूँ…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v:Float) {}
            override fun onBufferReceived(b:ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e:Int) { status.text="आवाज़ समझ नहीं आई। दोबारा बोलो या लिखो।" }
            override fun onResults(r:Bundle?) { val words=r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); val heard=words?.firstOrNull().orEmpty(); input.setText(heard); handle(heard) }
            override fun onPartialResults(p:Bundle?) {}
            override fun onEvent(t:Int,p:Bundle?) {}
        })
        val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE,"hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT,"ऐप का नाम बोलिए / Say the app name")
            putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("hi-IN","en-IN","en-US"))
        }
        speech?.startListening(i)
    }
    override fun onDestroy(){ speech?.destroy(); super.onDestroy() }
}