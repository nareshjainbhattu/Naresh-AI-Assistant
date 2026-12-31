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
        val sub = TextView(this).apply { text="Speak or type any installed app name in English or Hinglish"; textSize=14f; setTextColor(0xFFB5C3D5.toInt()); setPadding(0,8,0,18) }
        input = EditText(this).apply { hint="Example: Open Blinkit / Blinkit kholo"; setSingleLine(true); textSize=16f; setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); setPadding(14,12,14,12); setBackgroundColor(panel) }
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val go=Button(this).apply { text="Open"; setOnClickListener { handle(input.text.toString()) } }
        val mic=Button(this).apply { text="🎙 Speak"; setOnClickListener { listen() } }
        row.addView(go,LinearLayout.LayoutParams(0,-2,1f)); row.addView(mic,LinearLayout.LayoutParams(0,-2,1f))
        status=TextView(this).apply { text="Loading installed apps…"; setTextColor(mint); textSize=13f; setPadding(0,12,0,8) }
        val search=EditText(this).apply { hint="Filter app list"; setSingleLine(true); setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); addTextChangedListener(SimpleWatcher { showApps(it) }) }
        list=ListView(this).apply { dividerHeight=1; setOnItemClickListener { _,_,pos,_ -> visibleApps.getOrNull(pos)?.let { launch(it) } } }
        layout.addView(title); layout.addView(sub); layout.addView(input,LinearLayout.LayoutParams(-1,-2)); layout.addView(row)
        val access = Button(this).apply { text="Enable Assistant Accessibility"; setOnClickListener { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); status.text="Enable Naresh AI Assistant in Accessibility settings, then return here." } }
        layout.addView(access, LinearLayout.LayoutParams(-1,-2))
        layout.addView(status); layout.addView(search,LinearLayout.LayoutParams(-1,-2)); layout.addView(list,LinearLayout.LayoutParams(-1,0,1f))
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
        status.text="${apps.size} apps found. Say a name or choose from the list."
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
        if (q.isBlank()) { status.text = "Say or type an app name."; return }
        val qForms=forms(q)
        val best = apps.firstOrNull { app -> qForms.any { it in forms(app.label) || it in forms(app.packageName) } }
            ?: apps.firstOrNull { app -> qForms.any { qf -> forms(app.label).any { af -> af.contains(qf) || qf.contains(af) } } }
            ?: apps.map { it to similarity(latinize(q), latinize(it.label)) }.filter { it.second >= 0.62 }.maxByOrNull { it.second }?.first
        if (best != null) launch(best)
        else { status.text = "No app found for ‘$q’. Choose from the app list or type its name in English/Hinglish."; showApps("") }
    }


    // Understand requests to play a named song in YouTube, rather than merely opening YouTube.
    private fun handleMediaRequest(command: String): Boolean {
        val raw = norm(command)
        val hasYouTube = raw.contains("youtube") || raw.contains("यूट्यूब") || raw.contains("यु ट्यूब")
        val playWords = listOf("चलाओ","चला दो","बजा दो","प्ले","play","चलाना","सुनना","सुनाओ","गाना","chalao","chala do","bajao","play karo","play kar","gana","gaana","bhajan")
        val hasPlayIntent = playWords.any { raw.contains(it) }
        if (!hasYouTube || !hasPlayIntent) return false

        // Remove command words in either English/Hinglish or Devanagari, keeping the user's dynamic title.
        var query = raw
        val commandWords = listOf(
            "youtube", "यूट्यूब", "यु ट्यूब", "पर", "में", "pe", "par", "me",
            "please", "plz", "mujhe", "ye", "yeh", "this",
            "गाना", "गाने", "सॉन्ग", "song", "songs", "gana", "gaana",
            "भजन", "bhajan", "चलाओ", "चला दो", "बजा दो", "प्ले करो",
            "chalao", "chala do", "bajao", "play karo", "play kar",
            "सुनाओ", "सुनना है", "चलाना है"
        )
        commandWords.sortedByDescending { it.length }.forEach { word ->
            query = query.replace(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])"), " ")
        }
        query = norm(query)
        if (query.isBlank()) {
            status.text = "Which song or bhajan should I search for?"
            return true
        }

        try {
            // Ask the YouTube app to perform a search; fall back to its web search URL.
            val searchIntent = Intent(android.content.Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(android.app.SearchManager.QUERY, query)
            }
            startActivity(searchIntent)
            status.text = "Searching YouTube for '$query'… choose the correct result."
        } catch (e: Exception) {
            try {
                val url = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query)
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                status.text = "Searching YouTube for '$query'… choose the correct result."
            } catch (ex: Exception) {
                status.text = "Could not open YouTube search. Please update YouTube."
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
        if(intent!=null) try { startActivity(intent); status.text="Opening ${app.label}…" }
        catch(e:Exception){ status.text="Could not open ${app.label}: ${e.localizedMessage}" }
        else status.text="No launch activity available for ${app.label}."
    }

    private fun listen() {
        if(!SpeechRecognizer.isRecognitionAvailable(this)){ status.text="Speech recognition is unavailable on this phone."; return }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41);return}
        speech?.destroy(); speech=SpeechRecognizer.createSpeechRecognizer(this)
        speech?.setRecognitionListener(object: android.speech.RecognitionListener {
            override fun onReadyForSpeech(p:Bundle?) { status.text="Listening…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v:Float) {}
            override fun onBufferReceived(b:ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e:Int) { status.text="I didn't catch that. Try again or type it." }
            override fun onResults(r:Bundle?) { val words=r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); val heard=words?.firstOrNull().orEmpty(); input.setText(heard); handle(heard) }
            override fun onPartialResults(p:Bundle?) {}
            override fun onEvent(t:Int,p:Bundle?) {}
        })
        val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT,"Say an app name or YouTube song title in English or Hinglish")
            putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("en-IN","en-US","en-GB"))
        }
        speech?.startListening(i)
    }
    override fun onDestroy(){ speech?.destroy(); super.onDestroy() }
}