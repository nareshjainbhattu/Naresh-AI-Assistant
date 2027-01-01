package com.naresh.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.DocumentsContract
import android.net.Uri
import android.telecom.TelecomManager
import android.app.AlertDialog
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.*
import java.text.Normalizer
import java.util.Locale

// Combined v3.9 fixes build marker.
class MainActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var list: ListView
    private val apps = mutableListOf<AppEntry>()
    private var speech: SpeechRecognizer? = null
    data class AppEntry(val label: String, val packageName: String)
    private var visibleApps: List<AppEntry> = emptyList()
    private var pendingCallName: String? = null
    private var pendingSimSlot: Int? = null
    private var pendingCallPhone: String? = null
    private var pendingCallContact: String? = null
    private val waFiles = mutableListOf<Pair<String, Uri>>()
    private var pendingSaveUri: Uri? = null
    private var pendingPhoneFileQuery: String? = null
    private var pendingWhatsAppChatName: String? = null
    private var pendingWhatsAppPackage: String = "com.whatsapp"
    private var lastDocumentResults: List<Pair<String, Uri>> = emptyList()
    private var restoreDocumentResultsOnResume = false
    private var documentResultsDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11,18,32)
        window.navigationBarColor = android.graphics.Color.rgb(11,18,32)
        buildUi()
        loadApps()
        if (savedInstanceState != null) {
            val names = savedInstanceState.getStringArrayList("doc_result_names").orEmpty()
            val uris = savedInstanceState.getStringArrayList("doc_result_uris").orEmpty()
            lastDocumentResults = names.zip(uris).mapNotNull { (name, uri) ->
                try { name to Uri.parse(uri) } catch (_: Exception) { null }
            }
            restoreDocumentResultsOnResume = savedInstanceState.getBoolean("doc_restore_on_resume", false)
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
    }

    private fun buildUi() {
        val bg = 0xFF0B1220.toInt()
        val panel = 0xFF19283E.toInt()
        val mint = 0xFF75E2B7.toInt()
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(20,24,20,16); setBackgroundColor(bg) }
        val title = TextView(this).apply { text="NAResh AI"; textSize=28f; setTextColor(-1); gravity=Gravity.CENTER; typeface=android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD); setPadding(0,8,0,2) }
        val sub = TextView(this).apply { text="YOUR PERSONAL VOICE ASSISTANT"; textSize=11f; letterSpacing=0.16f; setTextColor(0xFF8FA6C4.toInt()); gravity=Gravity.CENTER; setPadding(0,2,0,18) }
        input = EditText(this).apply { hint="Example: Open Blinkit / Blinkit kholo"; setSingleLine(true); textSize=16f; setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); setPadding(14,12,14,12); setBackgroundColor(panel) }
        val voicePanel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setPadding(0,12,0,14) }
        val mic=TextView(this).apply {
            text="🎙"; textSize=42f; gravity=Gravity.CENTER; setTextColor(0xFF071521.toInt())
            background=android.graphics.drawable.GradientDrawable().apply { shape=android.graphics.drawable.GradientDrawable.OVAL; setColor(mint); setStroke(5,0xFF29465A.toInt()) }
            elevation=12f
            setOnClickListener { listen() }
        }
        val micParams=LinearLayout.LayoutParams(116,116).apply { gravity=Gravity.CENTER }
        voicePanel.addView(mic,micParams)
        val speakHint=TextView(this).apply { text="TAP TO SPEAK"; textSize=12f; letterSpacing=0.18f; setTextColor(mint); gravity=Gravity.CENTER; setPadding(0,10,0,0) }
        voicePanel.addView(speakHint)
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val go=Button(this).apply { text="Run command"; setOnClickListener { handle(input.text.toString()) } }
                val phoneFiles=Button(this).apply { text="Search All Phone Storage"; setOnClickListener { openPhoneFilesSearch() } }
        val allFilesAccess=Button(this).apply {
            text="Grant All Internal Storage Access"
            setOnClickListener { requestAllFilesAccess() }
        }
        row.addView(go,LinearLayout.LayoutParams(0,-2,1f))
        status=TextView(this).apply { text="Ready when you are"; setTextColor(mint); textSize=13f; gravity=Gravity.CENTER; setPadding(0,12,0,8) }
        val search=EditText(this).apply { hint="Filter app list"; setSingleLine(true); setTextColor(-1); setHintTextColor(0xFF91A1B6.toInt()); addTextChangedListener(SimpleWatcher { showApps(it) }) }
        list=ListView(this).apply { dividerHeight=1; divider=android.graphics.drawable.ColorDrawable(0xFF334155.toInt()); setBackgroundColor(0xFF142238.toInt()); setOnItemClickListener { _,_,pos,_ -> visibleApps.getOrNull(pos)?.let { launch(it) } } }
        layout.addView(title)
        layout.addView(sub)
        layout.addView(input,LinearLayout.LayoutParams(-1,-2))
        layout.addView(voicePanel,LinearLayout.LayoutParams(-1,-2))
        layout.addView(row,LinearLayout.LayoutParams(-1,-2))
        layout.addView(phoneFiles,LinearLayout.LayoutParams(-1,-2))
        layout.addView(allFilesAccess,LinearLayout.LayoutParams(-1,-2))
        layout.addView(status)
        layout.addView(search,LinearLayout.LayoutParams(-1,-2))
        layout.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        if (::list.isInitialized) {
            loadApps()
            if (hasAllFilesAccess()) status.text = "All files access enabled. Phone storage permission is ready."
        }
        if (restoreDocumentResultsOnResume && lastDocumentResults.isNotEmpty()) {
            restoreDocumentResultsOnResume = false
            showDocumentResults()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("doc_result_names", ArrayList(lastDocumentResults.map { it.first }))
        outState.putStringArrayList("doc_result_uris", ArrayList(lastDocumentResults.map { it.second.toString() }))
        outState.putBoolean("doc_restore_on_resume", restoreDocumentResultsOnResume)
    }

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
        list.adapter=object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, visibleApps.map { it.label }) {
            override fun getView(position:Int, convertView:android.view.View?, parent:android.view.ViewGroup):android.view.View {
                val row=super.getView(position,convertView,parent)
                (row as? TextView)?.apply {
                    setTextColor(0xFFF1F5F9.toInt())
                    textSize=16f
                    setPadding(24,22,18,22)
                    setBackgroundColor(0xFF142238.toInt())
                }
                return row
            }
        }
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
        if (handlePhoneFileRequest(command)) return
        if (handleWhatsAppChatRequest(command)) return
        if (handleCallRequest(command)) return
        if (handleMediaRequest(command)) return
        if (handleUniversalAppRequest(command)) return
        val q = commandName(command)
        if (q.isBlank()) { status.text = "Say or type an app name."; return }
        val qForms=forms(q)
        val best = apps.firstOrNull { app -> qForms.any { it in forms(app.label) || it in forms(app.packageName) } }
            ?: apps.firstOrNull { app -> qForms.any { qf -> forms(app.label).any { af -> af.contains(qf) || qf.contains(af) } } }
            ?: apps.map { it to similarity(latinize(q), latinize(it.label)) }.filter { it.second >= 0.62 }.maxByOrNull { it.second }?.first
        if (best != null) launch(best)
        else { status.text = "No app found for ‘$q’. Choose from the app list or type its name in English/Hinglish."; showApps("") }
    }



    // Resolve a spoken contact name, then open the system dialer for user-confirmed calling.

    private fun handlePhoneFileRequest(command:String):Boolean {
        val q=norm(command)
        val explicitPhone=listOf("phone file","phone files","phone storage","internal storage","all phone","my files","file manager","file explorer","downloads","download folder","फोन की फाइल","फोन में फाइल","फोन स्टोरेज","मोबाइल की फाइल","मोबाइल में फाइल","पूरे फोन","पूरे मोबाइल","डाउनलोड")
        val mentionsWhatsApp = q.contains("whatsapp") || q.contains("whats app") || q.contains("व्हाट्सएप")
        val fileIntent = listOf("file","files","document","documents","pdf","photo","image","फाइल","डॉक्यूमेंट","पीडीएफ","फोटो").any { q.contains(it) }
        val asks=explicitPhone.any { q.contains(it) } || (mentionsWhatsApp && fileIntent) ||
            ((q.contains("phone") || q.contains("mobile") || q.contains("फोन") || q.contains("मोबाइल")) &&
             listOf("file","files","document","documents","pdf","फाइल","डॉक्यूमेंट").any { q.contains(it) })
        if(!asks) return false
        val query=q.replace(Regex("(?i)phone|mobile|internal storage|all phone|my|files?|file manager|file explorer|find|search|please|in|from|the|whatsapp|whats app|व्हाट्सएप|फोन|मोबाइल|स्टोरेज|पूरे|में|की|मेरी|मेरे|ढूंढो|ढूंढ|खोजो|खोज")," ")
            .replace(Regex("\\s+")," ").trim()
        if (!hasAllFilesAccess()) requestAllFilesAccess()
        else if (query.isBlank()) openPhoneFilesSearch()
        else runDocumentSearch(query, emptyList())
        return true
    }

    private fun openPhoneFilesSearch() {
        if (!hasAllFilesAccess()) { requestAllFilesAccess(); return }
        val box=EditText(this).apply { hint="Enter file name or words inside the file"; setSingleLine(false); minLines=2 }
        AlertDialog.Builder(this).setTitle("Search Entire Phone Storage")
            .setMessage("Search shared internal storage for PDFs, photos and common documents.")
            .setView(box)
            .setPositiveButton("Search") { _,_ -> runDocumentSearch(box.text.toString().trim(), emptyList()) }
            .setNegativeButton("Cancel",null).show()
    }

    private fun hasAllFilesAccess(): Boolean =
        android.os.Build.VERSION.SDK_INT < 30 || android.os.Environment.isExternalStorageManager()

    private fun requestAllFilesAccess() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            status.text = "All files access is not required on this Android version."
            return
        }
        if (hasAllFilesAccess()) {
            status.text = "All files access is already enabled."
            return
        }
        try {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
            status.text = "Enable Allow access to manage all files, then return to Naresh AI."
        } catch (_: Exception) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                status.text = "Find Naresh AI and enable Allow access to manage all files."
            } catch (_: Exception) {
                status.text = "Could not open All files access settings."
            }
        }
    }

    private fun choosePhoneFolder(query:String?) {
        pendingPhoneFileQuery=query
        val intent=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        status.text="Choose a phone folder to search. You can select Downloads or Documents."
        startActivityForResult(intent,74)
    }

    // Open a direct WhatsApp chat by resolving the person's saved contact number.
    private fun handleWhatsAppChatRequest(command: String): Boolean {
        val q = norm(command)
        val mentionsWhatsApp = q.contains("whatsapp") || q.contains("whats app") || q.contains("व्हाट्सएप")
        val mentionsBusiness = q.contains("business") || q.contains("बिजनेस")
        val hasChatWord = listOf("chat", "conversation", "message", "चैट", "मैसेज", "बात").any { q.contains(it) }
        val hasOpenWord = listOf("open", "launch", "start", "खोल", "ओपन", "khol", "kholo", "open karo", "khol do", "खोलना").any { q.contains(it) }
        // Route WhatsApp + open commands here before the generic app launcher, even if speech
        // recognition drops the word "chat". If no contact name remains, ask for it; never
        // silently treat a named-chat request as a request to launch the WhatsApp home screen.
        if (!hasOpenWord || (!hasChatWord && !mentionsWhatsApp)) return false

        val business = mentionsBusiness || Regex("\\bwhats? ?app business\\b").containsMatchIn(q) ||
            q.contains("whatsapp business") || q.contains("व्हाट्सएप बिजनेस")
        var name = q
        // Remove common English, Hindi and Hinglish command phrases before matching the saved contact.
        val removals = listOf(
            "open the chat of", "open chat of", "open chat for", "open chat with", "open whatsapp", "open whats app", "whatsapp kholo", "whatsapp khol", "व्हाट्सएप खोलो", "व्हाट्सएप खोल",
            "open the conversation with", "open conversation with", "open the message of",
            "whatsapp business", "whats app business", "whatsapp", "whats app",
            "in business", "on whatsapp", "in whatsapp", "on the whatsapp", "in the whatsapp",
            "chat box", "conversation", "message", "chat", "please", "the", "of", "with", "in", "on", "for", "to",
            "व्हाट्सएप बिजनेस", "व्हाट्सएप", "चैट बॉक्स", "चैट", "मैसेज", "बात",
            "खोलकर", "खोल दो", "खोलो", "खोल", "ओपन करो", "ओपन", "कर दो", "करो", "करना",
            "kholkar", "khol do", "kholo", "khol", "open karo", "kar do", "karo",
            "mein", "me", "par", "ka", "ki", "ke", "ko", "ca", "सीए", "जरा", "मुझे", "please"
        )
        removals.sortedByDescending { it.length }.forEach { word ->
            name = name.replace(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])"), " ")
        }
        name = norm(name)
        if (name.isBlank()) { status.text = "किस व्यक्ति की WhatsApp chat खोलनी है?"; return true }
        val targetPackage = if (business) "com.whatsapp.w4b" else "com.whatsapp"
        if (packageManager.getLaunchIntentForPackage(targetPackage) == null) {
            status.text = if (business) "WhatsApp Business is not installed or enabled on this phone." else "WhatsApp is not installed or enabled on this phone."
            return true
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingWhatsAppChatName = name
            pendingWhatsAppPackage = targetPackage
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 45)
            status.text = "Allow Contacts access to find $name and open the WhatsApp chat."
        } else openWhatsAppChatForContact(name, targetPackage)
        return true
    }

    private fun openWhatsAppChatForContact(name: String, targetPackage: String) {
        val exactMatches = mutableListOf<Pair<String,String>>()
        val fuzzyMatches = mutableListOf<Pair<String,String>>()
        val seenNumbers = mutableSetOf<String>()
        val wanted = norm(latinize(name))
        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )?.use { cursor ->
                val ni = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val pi = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val contactName = cursor.getString(ni) ?: continue
                    val phone = cursor.getString(pi) ?: continue
                    val normalizedName = norm(latinize(contactName))
                    val normalizedPhone = phone.filter { it.isDigit() }
                    if (normalizedPhone.isBlank() || !seenNumbers.add(normalizedPhone)) continue

                    // Prefer exact saved-name matches. Keep every distinct number for that name.
                    if (normalizedName == wanted) {
                        exactMatches.add(contactName to phone)
                    } else {
                        val wantedTokens = wanted.split(" ").filter { it.length > 1 }
                        val actualTokens = normalizedName.split(" ").filter { it.length > 1 }
                        val hits = wantedTokens.count { w -> actualTokens.any { c ->
                            c == w || c.startsWith(w) || w.startsWith(c) ||
                                (minOf(w.length, c.length) >= 4 && similarity(w, c) >= 0.72)
                        } }
                        val coverage = hits.toDouble() / maxOf(wantedTokens.size, 1)
                        if (wantedTokens.isNotEmpty() && coverage >= 0.80) {
                            fuzzyMatches.add(contactName to phone)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            status.text = "Could not read contacts: ${e.localizedMessage}"
            return
        }

        val ranked = if (exactMatches.isNotEmpty()) exactMatches else
            fuzzyMatches.sortedByDescending { similarity(wanted, norm(latinize(it.first))) }.take(8)

        if (ranked.isEmpty()) {
            status.text = "Contact '$name' not found. Save the person in your phone contacts first."
            return
        }
        if (ranked.size > 1) {
            val labels = ranked.mapIndexed { index, item -> "Number ${index + 1}: ${item.first} — ${item.second}" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Choose WhatsApp number")
                .setItems(labels) { _, which ->
                    launchWhatsAppChat(ranked[which].second, targetPackage)
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            launchWhatsAppChat(ranked[0].second, targetPackage)
        }
    }

    private fun launchWhatsAppChat(phone: String, targetPackage: String) {
        var digits=phone.filter { it.isDigit() }
        if(digits.length==10) digits="91$digits"
        val uri=Uri.parse("https://wa.me/$digits")
        try {
            val intent=Intent(Intent.ACTION_VIEW,uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if(packageManager.getLaunchIntentForPackage(targetPackage)!=null) intent.setPackage(targetPackage)
            startActivity(intent)
            status.text="Opening WhatsApp chat for $phone…"
        } catch(e:Exception) {
            status.text="Could not open WhatsApp chat. Check that WhatsApp is installed and the contact has a valid number."
        }
    }

    private fun handleWhatsAppRequest(command: String): Boolean {
        val q = norm(command)
        // Natural spoken references to previously sent or received WhatsApp documents.
        val documentWords = listOf(
            "file","files","photo","image","pdf","document","documents","media",
            "gst","invoice","certificate","statement","bill","receipt","report",
            "deed","hof","agreement","contract","property","registry","sent","received",
            "aadhaar","aadhar","adhar","आधार","आधार कार्ड","pan","पैन","passport","पासपोर्ट",
            "driving licence","driving license","license","licence","voter id","voter",
            "cheque","check","bank","insurance","policy","marksheet","degree","resume",
            "फोटो","पीडीएफ","फाइल","डॉक्यूमेंट","सर्टिफिकेट","बिल","रसीद","पासबुक",
            "डीड","एग्रीमेंट","भेजा","भेजी","भेजे","भेजा था","भेजी थी","मिला","मिली"
        )
        val mentionsWhatsApp = q.contains("whatsapp") || q.contains("whats app") || q.contains("व्हाट्सएप")
        val hasDocumentIntent = documentWords.any { q.contains(it) } ||
            Regex("(?i)\\b(open|find|search|show|get|send|share|need|want)\\b.*\\b(my|the|this|that)\\b").containsMatchIn(q) ||
            listOf("खोल","ढूंढ","ढूँढ","दिखा","निकाल","भेज","चाहिए","मुझे वो","मुझे वह").any { q.contains(it) }
        if (!hasDocumentIntent && !mentionsWhatsApp) return false
        // A plain request to launch WhatsApp should still open the app.
        if (mentionsWhatsApp && !hasDocumentIntent) return false
        val prefs=getSharedPreferences("naresh_assistant",MODE_PRIVATE)
        val roots=listOfNotNull(
            prefs.getString("whatsapp_tree",null)?.let { Uri.parse(it) },
            prefs.getString("whatsapp_business_tree",null)?.let { Uri.parse(it) }
        )
        val query=q.replace(Regex("(?i)\\b(whatsapp|whats app|please|find|search|show|open|opened|get|give|bring|send|share|need|want|my|me|the|a|an|this|that|pdf|file|files|document|documents|gst|certificate|certificates|invoice|bill|deed|agreement|chahiye|chaiye|dikhao|dhoondo|khol|kholna|mujhe|maine|mera|meri|mere|mujhko|wo|woh|kisi|ko|bheja|bheji|bheje|tha|thi|the|hai|ho|do|de|dena|kar|karo|i|had|sent|someone|somebody|to|it)\\b")," ")
            .replace(Regex("\\s+")," ").trim()
        if(roots.isEmpty()) { status.text="Select WhatsApp Media folders first."; showWhatsAppSources() }
        else if(query.isBlank()) searchWhatsAppFiles() else runDocumentSearch(query,roots)
        return true
    }
    private fun showWhatsAppSources() {
        val prefs=getSharedPreferences("naresh_assistant",MODE_PRIVATE)
        val options=arrayOf(
            if(prefs.contains("whatsapp_tree")) "WhatsApp folder ✓ (change)" else "Select WhatsApp folder",
            if(prefs.contains("whatsapp_business_tree")) "WhatsApp Business folder ✓ (change)" else "Select WhatsApp Business folder",
            "Show files from selected folders"
        )
        AlertDialog.Builder(this).setTitle("WhatsApp media folders").setItems(options) { _,which ->
            when(which) {
                0 -> chooseWhatsAppFolder(71,"WhatsApp")
                1 -> chooseWhatsAppFolder(73,"WhatsApp Business")
                2 -> searchWhatsAppFiles()
            }
        }.setNegativeButton("Close",null).show()
    }
    private fun chooseWhatsAppFolder(requestCode:Int,label:String) {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        status.text="Select the $label Media folder (including Sent files)."
        startActivityForResult(i,requestCode)
    }
    @Deprecated("Legacy activity result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==72 && resultCode==RESULT_OK) {
            val dest=data?.data; val src=pendingSaveUri; pendingSaveUri=null
            if(dest!=null && src!=null) try { contentResolver.openInputStream(src)?.use { input -> contentResolver.openOutputStream(dest)?.use { output -> input.copyTo(output) } }; status.text="File saved." } catch(ex:Exception) { status.text="Save failed." }
        }
        if(requestCode==74 && resultCode==RESULT_OK) {
            val uri=data?.data ?: return
            val flags=data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            try { contentResolver.takePersistableUriPermission(uri,flags) } catch (_:Exception) {}
            val query=pendingPhoneFileQuery ?: ""
            pendingPhoneFileQuery=null
            if(query.isBlank()) {
                val box=EditText(this).apply { hint="Enter file name or words inside the file" }
                AlertDialog.Builder(this).setTitle("Search phone files").setView(box)
                    .setPositiveButton("Search") { _,_ -> runDocumentSearch(box.text.toString().trim(),listOf(uri)) }
                    .setNegativeButton("Cancel",null).show()
            } else runDocumentSearch(query,listOf(uri))
        }
        if((requestCode==71 || requestCode==73) && resultCode==RESULT_OK) {
            val uri=data?.data ?: return
            val flags=data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            try { contentResolver.takePersistableUriPermission(uri,flags) } catch (_:Exception) {}
            val key=if(requestCode==71) "whatsapp_tree" else "whatsapp_business_tree"
            getSharedPreferences("naresh_assistant",MODE_PRIVATE).edit().putString(key,uri.toString()).apply()
            searchWhatsAppFiles()
        }
    }
    private fun searchWhatsAppFiles() {
        val prefs=getSharedPreferences("naresh_assistant",MODE_PRIVATE)
        val roots=listOfNotNull(
            prefs.getString("whatsapp_tree",null)?.let { Uri.parse(it) },
            prefs.getString("whatsapp_business_tree",null)?.let { Uri.parse(it) }
        )
        if(roots.isEmpty()) { status.text="Select WhatsApp Media folders first."; showWhatsAppSources(); return }
        val box=EditText(this).apply { hint="Enter the document name or search words"; setSingleLine(false); minLines=2 }
        AlertDialog.Builder(this).setTitle("Search WhatsApp documents")
            .setMessage("What document are you looking for? Enter its name or any words you remember from the document.")
            .setView(box)
            .setPositiveButton("Search") { _,_ -> runDocumentSearch(box.text.toString().trim(),roots) }
            .setNegativeButton("Cancel",null).show()
    }

    private fun runDocumentSearch(query:String,roots:List<Uri>) {
        if(query.isBlank()) { status.text="Please tell me which document you need."; return }
        status.text=if (roots.isEmpty()) "Searching all phone storage…" else "Searching WhatsApp documents and photos…"
        val progressLayout=android.widget.LinearLayout(this).apply {
            orientation=android.widget.LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER_VERTICAL
            setPadding(48,36,48,36)
            addView(android.widget.ProgressBar(this@MainActivity).apply { isIndeterminate=true })
            addView(android.widget.TextView(this@MainActivity).apply {
                text=if (roots.isEmpty()) "Searching all phone storage…\nPlease wait. This window will stay open until the search finishes." else "Searching WhatsApp documents and photos…\nPlease wait. This window will stay open until the search finishes."
                textSize=16f
                setPadding(32,0,0,0)
            },android.widget.LinearLayout.LayoutParams(0,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,1f))
        }
        val progressDialog=AlertDialog.Builder(this).setTitle(if (roots.isEmpty()) "Searching phone storage" else "Searching WhatsApp").setView(progressLayout).setCancelable(false).create()
        progressDialog.setCanceledOnTouchOutside(false)
        progressDialog.show()
        progressDialog.setCancelable(false)
        progressDialog.setCanceledOnTouchOutside(false)
        Thread {
            val found=mutableListOf<Pair<String,Uri>>()
            val candidates=mutableListOf<Pair<String,Uri>>()
            var searchError:String?=null
            try {
                if (roots.isEmpty()) collectAllSharedStorageFiles(candidates)
                else roots.forEach { root -> collectSearchableFiles(root,DocumentsContract.getTreeDocumentId(root),0,candidates) }
                val terms=norm(query).split(" ").filter { it.length>1 }.distinct()
                fun isStrongMatch(text:String):Boolean {
                    val clean=norm(text)
                    if (terms.isEmpty() || clean.isBlank()) return false
                    val words=clean.split(" ").filter { it.isNotBlank() }
                    val hits=terms.count { term -> words.any { word ->
                        word==term || word.contains(term) || term.contains(word) ||
                            (minOf(word.length,term.length)>=3 && similarity(word,term)>=0.56)
                    } }
                    return hits==terms.size
                }
                // OCR often joins/splits company names or confuses similar letters.
                fun isOcrMatch(text:String):Boolean {
                    if (isStrongMatch(text)) return true
                    val compactQuery=terms.joinToString("").filter { it.isLetterOrDigit() }
                    val words=norm(text).split(" ").filter { it.isNotBlank() }
                    if (compactQuery.length<5 || words.isEmpty()) return false
                    for (start in words.indices) {
                        var joined=""
                        for (end in start until minOf(words.size,start+3)) {
                            joined += words[end].filter { it.isLetterOrDigit() }
                            if (joined.length>=5 && similarity(compactQuery,joined)>=0.64) return true
                        }
                    }
                    return false
                }
                val filenameMatches=candidates.filter { item -> isStrongMatch(item.first) }
                found.addAll(filenameMatches)
                // Always scan document contents too; invoice issuer may only appear inside the PDF.
                val recognizer=com.google.mlkit.vision.text.TextRecognition.getClient(
                    com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
                try {
                    // OCR/content extraction is limited to documents. Photos remain searchable by filename,
                    // but are not opened for OCR so large photo libraries do not slow every search.
                    // Search every collected supported document, not only the newest 2,000.
                    // PDFs are processed first because their contents are commonly image-only scans.
                    val scanItems=candidates.filter { item ->
                        item.first.lowercase(Locale.ROOT).let { it.endsWith(".pdf") ||
                            it.endsWith(".txt") || it.endsWith(".rtf") || it.endsWith(".csv") ||
                            it.endsWith(".doc") || it.endsWith(".docx") || it.endsWith(".xls") ||
                            it.endsWith(".xlsx") || it.endsWith(".ppt") || it.endsWith(".pptx") }
                    }.sortedBy { if (it.first.lowercase(Locale.ROOT).endsWith(".pdf")) 0 else 1 }
                    for(item in scanItems) {
                        var body=""
                        try {
                            val mime=contentResolver.getType(item.second).orEmpty()
                            val ext=item.first.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if(mime=="text/plain" || ext in setOf("txt","rtf","csv")) {
                                body=contentResolver.openInputStream(item.second)?.bufferedReader()?.use { it.readText().take(1000000) }.orEmpty()
                            } else if(mime=="application/pdf" || ext=="pdf") {
                                contentResolver.openFileDescriptor(item.second,"r")?.use { pfd ->
                                    android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                                        // Rasterize PDF pages at a consistent readable resolution before ML Kit OCR.
                                        // Some Android PDF viewers return pages larger than the bitmap cap;
                                        // render with an explicit destination rectangle and scale matrix.
                                        for(pageIndex in 0 until renderer.pageCount) {
                                            renderer.openPage(pageIndex).use { page ->
                                                val scale=minOf(1800f/page.width.toFloat(),2400f/page.height.toFloat(),2f)
                                                val bitmapWidth=(page.width*scale).toInt().coerceAtLeast(1)
                                                val bitmapHeight=(page.height*scale).toInt().coerceAtLeast(1)
                                                val bitmap=android.graphics.Bitmap.createBitmap(bitmapWidth,bitmapHeight,android.graphics.Bitmap.Config.ARGB_8888)
                                                try {
                                                    val matrix=android.graphics.Matrix().apply { setScale(scale,scale) }
                                                    val destination=android.graphics.Rect(0,0,bitmapWidth,bitmapHeight)
                                                    page.render(bitmap,destination,matrix,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                    val image=com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap,0)
                                                    body += com.google.android.gms.tasks.Tasks.await(recognizer.process(image)).text + " "
                                                } finally { bitmap.recycle() }
                                            }
                                        }
                                    }
                                }
                            } else if(mime.startsWith("image/") || item.first.matches(Regex("(?i).*\\.(jpg|jpeg|png|webp|heic)$"))) {
                                val image=com.google.mlkit.vision.common.InputImage.fromFilePath(this,item.second)
                                body=com.google.android.gms.tasks.Tasks.await(recognizer.process(image)).text
                            } else {
                                if(ext in setOf("docx","xlsx","pptx")) body=readOfficeText(item.second,ext)
                            }
                        } catch (_:Exception) {}
                        if(isOcrMatch(body) && found.none { it.second==item.second }) found.add(item)
                    }
                } finally { recognizer.close() }
            } catch (e:Exception) { searchError=e.message ?: "Search could not be completed." }
            runOnUiThread {
                progressDialog.dismiss()
                if(searchError!=null) {
                    status.text="Search failed: " + searchError
                    return@runOnUiThread
                }
                if(found.isEmpty()) {
                    status.text=if (roots.isEmpty()) "No matching file found in shared phone storage." else "No match found. Make sure the WhatsApp Media folder is selected and the document is saved there."
                    return@runOnUiThread
                }
                lastDocumentResults = found.toList()
                status.text="Found " + found.size + " matching document(s). Select one to open; returning from the viewer will bring this list back."
                showDocumentResults()
            }
        }.start()
    }

    private fun showDocumentResults() {
        if (lastDocumentResults.isEmpty() || isFinishing) return
        documentResultsDialog?.dismiss()
        val results = lastDocumentResults
        val resultsView = ListView(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_list_item_1,
                results.mapIndexed { index, item -> "${index + 1}. ${item.first}" })
            setOnItemClickListener { _, _, which, _ ->
                val selected = results.getOrNull(which) ?: return@setOnItemClickListener
                restoreDocumentResultsOnResume = true
                documentResultsDialog?.dismiss()
                documentResultsDialog = null
                status.text = "Opening: ${selected.first}"
                openWhatsAppFile(selected.second)
            }
        }
        documentResultsDialog = AlertDialog.Builder(this)
            .setTitle("Matching documents (${results.size})")
            .setView(resultsView)
            .setPositiveButton("Close", null)
            .create()
        documentResultsDialog?.setOnDismissListener { documentResultsDialog = null }
        documentResultsDialog?.show()
        documentResultsDialog?.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            (resources.displayMetrics.heightPixels * 0.72f).toInt()
        )
    }

    private fun readOfficeText(uri:Uri, extension:String):String {
        val wanted=if(extension=="docx") setOf("word/document.xml","word/header1.xml","word/footer1.xml")
            else if(extension=="xlsx") setOf("xl/sharedStrings.xml","xl/workbook.xml") + (1..100).map { "xl/worksheets/sheet$it.xml" }
            else if(extension=="pptx") (1..200).map { "ppt/slides/slide$it.xml" }.toSet()
            else emptySet()
        val out=StringBuilder()
        contentResolver.openInputStream(uri)?.use { input ->
            java.util.zip.ZipInputStream(input).use { zip ->
                var entry=zip.nextEntry
                while(entry!=null) {
                    if(entry.name in wanted) {
                        val bytes=zip.readBytes()
                        val xml=String(bytes,Charsets.UTF_8)
                        val text=xml.replace(Regex("<[^>]+>")," ")
                            .replace("&amp;","&").replace("&lt;","<").replace("&gt;",">")
                            .replace("&quot;","\"").replace("&apos;","'")
                            .replace(Regex("\\s+")," ")
                        out.append(text).append(' ')
                    }
                    zip.closeEntry()
                    entry=zip.nextEntry
                }
            }
        }
        return out.toString()
    }

    private fun collectAllSharedStorageFiles(out:MutableList<Pair<String,Uri>>) {
        if (!hasAllFilesAccess()) throw SecurityException("Allow access to manage all files in Android Settings first.")
        val collection=android.provider.MediaStore.Files.getContentUri("external")
        val projection=arrayOf(
            android.provider.MediaStore.Files.FileColumns._ID,
            android.provider.MediaStore.Files.FileColumns.DISPLAY_NAME
        )
        // Do not filter by MEDIA_TYPE or MIME_TYPE here: Android vendors classify PDFs,
        // downloads and documents differently, which caused valid files to be skipped.
        contentResolver.query(collection,projection,null,null,
            android.provider.MediaStore.Files.FileColumns.DATE_MODIFIED+" DESC")?.use { cur ->
            val idCol=cur.getColumnIndexOrThrow(android.provider.MediaStore.Files.FileColumns._ID)
            val nameCol=cur.getColumnIndexOrThrow(android.provider.MediaStore.Files.FileColumns.DISPLAY_NAME)
            while(cur.moveToNext() && out.size<20000) {
                val id=cur.getLong(idCol)
                val name=cur.getString(nameCol) ?: continue
                val lower=name.lowercase(Locale.ROOT)
                if (lower.endsWith(".pdf") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                    lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".heic") ||
                    lower.endsWith(".doc") || lower.endsWith(".docx") || lower.endsWith(".xls") ||
                    lower.endsWith(".xlsx") || lower.endsWith(".pptx") || lower.endsWith(".ppt") || lower.endsWith(".pptx") ||
                    lower.endsWith(".txt") || lower.endsWith(".rtf") || lower.endsWith(".csv")) {
                    out.add(name to android.content.ContentUris.withAppendedId(collection,id))
                }
            }
        } ?: throw IllegalStateException("Android did not return phone storage files. Check All files access permission.")
    }

    private fun collectSearchableFiles(tree:Uri,parentId:String,depth:Int,out:MutableList<Pair<String,Uri>>) {
        if(depth>20 || out.size>=2000) return
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parentId)
        val projection=arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE)
        try { contentResolver.query(children,projection,null,null,DocumentsContract.Document.COLUMN_LAST_MODIFIED+" DESC")?.use { cur ->
            val idCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while(cur.moveToNext() && out.size<2000) {
                val id=cur.getString(idCol) ?: continue
                val name=cur.getString(nameCol) ?: "WhatsApp document"
                val mime=cur.getString(mimeCol) ?: ""
                if(mime==DocumentsContract.Document.MIME_TYPE_DIR) collectSearchableFiles(tree,id,depth+1,out)
                else if(mime=="application/pdf" || mime.startsWith("image/") || mime=="text/plain" ||
                    name.matches(Regex("(?i).*\\.(pdf|jpg|jpeg|png|webp|heic|txt|docx|xlsx|pptx)$")))
                    out.add(name to DocumentsContract.buildDocumentUriUsingTree(tree,id))
            }
        } } catch (_:Exception) {}
    }

    private fun scanWhatsAppFolder(tree:Uri,parentId:String,depth:Int) {
        if(depth>8 || waFiles.size>=500) return
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parentId)
        val projection=arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE)
        try { contentResolver.query(children,projection,null,null,DocumentsContract.Document.COLUMN_LAST_MODIFIED+" DESC")?.use { cur ->
            val idCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol=cur.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while(cur.moveToNext() && waFiles.size<500) {
                val id=cur.getString(idCol) ?: continue
                val name=cur.getString(nameCol) ?: "WhatsApp file"
                val mime=cur.getString(mimeCol) ?: ""
                if(mime==DocumentsContract.Document.MIME_TYPE_DIR) scanWhatsAppFolder(tree,id,depth+1)
                else if(mime.startsWith("image/") || mime=="application/pdf" || name.lowercase(Locale.ROOT).endsWith(".pdf"))
                    waFiles.add(name to DocumentsContract.buildDocumentUriUsingTree(tree,id))
            }
        } } catch (_:Exception) {}
    }
    private fun openWhatsAppFile(uri:Uri) {
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_:Exception) { status.text="No app available to open this file." }
    }
    private fun shareWhatsAppFile(uri:Uri) {
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(contentResolver.getType(uri) ?: "*/*").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Send WhatsApp file")) }
        catch (_:Exception) { status.text="Could not share this file." }
    }
    private fun saveWhatsAppFile(uri:Uri,name:String) {
        pendingSaveUri=uri
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(contentResolver.getType(uri) ?: "*/*").putExtra(Intent.EXTRA_TITLE,name),72)
    }

    private fun handleCallRequest(command: String): Boolean {
        var raw = norm(command)
        raw = raw.replace(Regex("^(?:open|launch|start) (?:the )?(?:phone|dialer) app and "), "")
            .replace(Regex("^(?:mujhe )?(?:phone app )?"), "")
        val simOne = Regex("\\b(?:from )?sim ?(?:1|one|won|van)(?: se)?\\b")
        val simTwo = Regex("\\b(?:from )?sim ?(?:2|two|too|do)(?: se)?\\b")
        val simSlot = when {
            simOne.containsMatchIn(raw) || raw.contains("पहली सिम") || raw.contains("सिम एक") -> 1
            simTwo.containsMatchIn(raw) || raw.contains("दूसरी सिम") || raw.contains("सिम दो") -> 2
            else -> null
        }
        raw = raw.replace(simOne, " ").replace(simTwo, " ")
            .replace("पहली सिम", " ").replace("दूसरी सिम", " ")
            .replace("सिम एक", " ").replace("सिम दो", " ").trim()
        val patterns = listOf(
            Regex("^(?:please )?call to (.+)$"),
            Regex("^(?:please )?call (.+)$"),
            Regex("^(.+?)\\s+(?:ko|to)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|laga do)$"),
            Regex("^(.+?)\\s+(?:ko|to)\\s+call$"),
            Regex("^(.+?)\\s+(?:from )?sim ?(?:1|one|won|van|2|two|too|do)$"),
            Regex("^(?:कॉल करो|कॉल लगाओ|फोन करो)\\s+(.+)$"),
            Regex("^(.+?)\\s+को\\s+(?:कॉल|फोन)\\s+(?:करो|कर दो|लगाओ|लगा दो)$")
        )
        val name = patterns.firstNotNullOfOrNull { it.matchEntire(raw)?.groupValues?.getOrNull(1)?.trim() }
            ?.trim(' ', '.', ',', '!', '?')
        if (name.isNullOrBlank()) return false
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingCallName = name
            pendingSimSlot = simSlot
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 42)
            status.text = "Allow Contacts access to find $name."
            return true
        }
        findContactAndDial(name, simSlot)
        return true
    }

    private fun findContactAndDial(name: String, simSlot: Int? = null) {
        val matches = mutableListOf<Pair<String, String>>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        try {
            contentResolver.query(uri, projection, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { cursor ->
                val ni = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val pi = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val n = cursor.getString(ni) ?: continue
                    val p = cursor.getString(pi) ?: continue
                    val query = norm(latinize(name))
                    val contact = norm(latinize(n))
                    val queryTokens = query.split(" ").filter { it.length > 1 }
                    val contactTokens = contact.split(" ").filter { it.length > 1 }
                    val tokenHits = queryTokens.count { q -> contactTokens.any { c -> c == q || c.startsWith(q) || q.startsWith(c) } }
                    val tokenScore = tokenHits.toDouble() / maxOf(queryTokens.size, 1)
                    val nameScore = similarity(query, contact)
                    if (contact == query || (queryTokens.isNotEmpty() && tokenHits == queryTokens.size) ||
                        (query.length >= 5 && nameScore >= 0.82)) {
                        if (matches.none { it.second == p }) matches.add(n to p)
                    }
                }
            }
        } catch (e: Exception) {
            status.text = "Could not read contacts: ${e.localizedMessage}"
            return
        }
        val ranked = matches.sortedByDescending { similarity(latinize(name), latinize(it.first)) }.take(8)
        if (ranked.isEmpty()) {
            status.text = "No matching contact found for '$name'. Check the spelling or save the contact."
            return
        }
        // If there is exactly one match, call it directly instead of stopping at a chooser.
        if (ranked.size == 1) {
            openDialerWithSim(ranked[0].first, ranked[0].second, simSlot)
            return
        }
        val labels = ranked.map { "${it.first}\n${it.second}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose contact to call")
            .setItems(labels) { _, which ->
                val phone = ranked[which].second
                openDialerWithSim(ranked[which].first, phone, simSlot)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    private fun openDialerWithSim(contactName: String, phone: String, requestedSlot: Int?) {
        var intent = Intent(Intent.ACTION_CALL, android.net.Uri.fromParts("tel", phone, null))
        if (requestedSlot != null && checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            pendingCallPhone = phone
            pendingCallContact = contactName
            pendingSimSlot = requestedSlot
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 44)
            status.text = "Allow phone state access to identify SIM $requestedSlot."
            return
        }
        if (requestedSlot != null) {
            try {
                val telecom = getSystemService(TELECOM_SERVICE) as TelecomManager
                val accounts = telecom.callCapablePhoneAccounts
                val subscriptionManager = getSystemService(TELEPHONY_SUBSCRIPTION_SERVICE) as android.telephony.SubscriptionManager
                val subscriptions = subscriptionManager.activeSubscriptionInfoList.orEmpty()
                val targetSubscription = subscriptions.firstOrNull { it.simSlotIndex == requestedSlot - 1 }
                val matching = accounts.firstOrNull { handle ->
                    val label = telecom.getPhoneAccount(handle)?.label?.toString().orEmpty().lowercase(Locale.ROOT)
                    val id = handle.id.lowercase(Locale.ROOT)
                    val subId = targetSubscription?.subscriptionId?.toString()
                    label.contains("sim $requestedSlot") || label.contains("sim$requestedSlot") ||
                        (subId != null && (id == subId || id.contains(subId)))
                }
                if (matching == null) {
                    status.text = "SIM $requestedSlot is active, but Android did not expose its calling account. No call was placed."
                    return
                }
                intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, matching)
            } catch (e: Exception) {
                status.text = "Could not select SIM $requestedSlot. No call was placed."
                return
            }
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingCallPhone = phone
            pendingCallContact = contactName
            pendingSimSlot = requestedSlot
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 43)
            status.text = "Allow phone permission to place the call."
            return
        }
        try {
            startActivity(intent)
            status.text = "Calling $contactName."
        } catch (e: Exception) {
            status.text = "Could not place call: ${e.localizedMessage}"
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 45) {
            val name=pendingWhatsAppChatName
            val target=pendingWhatsAppPackage
            pendingWhatsAppChatName=null
            if(grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED && name!=null) openWhatsAppChatForContact(name,target)
            else status.text="Contacts permission is needed to find the WhatsApp contact."
        }
        if (requestCode == 42) {
            val name = pendingCallName
            val sim = pendingSimSlot
            pendingCallName = null
            pendingSimSlot = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && name != null) findContactAndDial(name, sim)
            else status.text = "Contacts permission is needed to find a person by name."
        }
        if (requestCode == 43) {
            val phone = pendingCallPhone
            val contact = pendingCallContact
            val sim = pendingSimSlot
            pendingCallPhone = null
            pendingCallContact = null
            pendingSimSlot = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && phone != null && contact != null) {
                openDialerWithSim(contact, phone, sim)
            } else status.text = "Phone permission was not granted; no call was placed."
        }
        if (requestCode == 44) {
            val phone = pendingCallPhone
            val contact = pendingCallContact
            val sim = pendingSimSlot
            pendingCallPhone = null
            pendingCallContact = null
            pendingSimSlot = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && phone != null && contact != null) {
                openDialerWithSim(contact, phone, sim)
            } else status.text = "Phone state permission was not granted; SIM could not be identified."
        }
    }

    // Understand requests to play a named song in YouTube, rather than merely opening YouTube.
    private fun handleMediaRequest(command: String): Boolean {
        val raw = norm(command)
        val youtube = raw.contains("youtube") || raw.contains("यूट्यूब") || raw.contains("यु ट्यूब")
        val spotify = raw.contains("spotify") || raw.contains("स्पॉटिफाई") || raw.contains("स्पॉटिफ़ाई") || raw.contains("स्पोटीफाई")
        val playWords = listOf("चलाओ","चला दो","बजा दो","प्ले","play","चलाना","सुनना","सुनाओ","गाना","chalao","chala do","bajao","play karo","play kar","gana","gaana","bhajan","सुनने")
        val hasPlayIntent = playWords.any { raw.contains(it) }
        if ((!youtube && !spotify) || !hasPlayIntent) return false

        var query = raw
        val commandWords = listOf(
            "spotify","स्पॉटिफाई","स्पॉटिफ़ाई","स्पोटीफाई","youtube","यूट्यूब","यु ट्यूब",
            "पर","में","pe","par","me","please","plz","mujhe","this",
            "गाना","गाने","सॉन्ग","song","songs","gana","gaana","भजन","bhajan",
            "चलाओ","चला दो","बजा दो","प्ले करो","प्ले","play","चलाना","सुनना","सुनाओ",
            "chalao","chala do","bajao","play karo","play kar","please play",
            "का","की","के","वाला","वाली","वाले","मुझे","मेरे","मेरा","मेरी",
            "कर दो","करो","दो","है","karo","kar do","karna","kar dena","bajao","sunao","suna do","lagao","lagao na"
        )
        commandWords.sortedByDescending { it.length }.forEach { word ->
            query = query.replace(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])"), " ")
        }
        query = norm(query)
        if (query.isBlank()) {
            status.text = "Which singer or song should I search for?"
            return true
        }

        if (spotify) {
            try {
                val spotifyUri = android.net.Uri.parse("spotify:search:" + android.net.Uri.encode(query))
                startActivity(Intent(Intent.ACTION_VIEW, spotifyUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                status.text = "Searching Spotify for '$query'. Tap the matching song to play."
            } catch (_: Exception) {
                try {
                    val url = "https://open.spotify.com/search/" + android.net.Uri.encode(query)
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                    status.text = "Searching Spotify for '$query'. Tap the matching song to play."
                } catch (e: Exception) {
                    status.text = "Could not open Spotify. Please check that Spotify is installed and try again."
                }
            }
            return true
        }

        try {
            val searchIntent = Intent(android.content.Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(android.app.SearchManager.QUERY, query)
            }
            startActivity(searchIntent)
            status.text = "Searching YouTube for '$query'… choose the correct result."
        } catch (_: Exception) {
            try {
                val url = "https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query)
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                status.text = "Searching YouTube for '$query'… choose the correct result."
            } catch (_: Exception) {
                status.text = "Could not open YouTube search. Please update YouTube."
            }
        }
        return true
    }


    // Generic app routing: resolve the installed app dynamically, then try its standard search intent.
    // If an app does not expose search, open it and tell the user what to search for.
    private fun handleUniversalAppRequest(command: String): Boolean {
        val raw = norm(command)
        val actionWords = listOf(
            "search","find","look for","show me","show","play","watch","listen to","open","launch","start",
            "खोजो","खोज","ढूंढो","ढूंढ","दिखाओ","चलाओ","बजाओ","सुनाओ","देखो","खोलो","खोल दो",
            "mein","me","par","pe","inside","in","on","please","plz","mujhe","करो","कर दो","do"
        )
        val asksAction = actionWords.any { raw.contains(it) }
        if (!asksAction) return false

        val candidates = apps.mapNotNull { app ->
            val names = (forms(app.label) + forms(app.packageName.substringAfterLast('.')))
                .filter { it.length >= 3 }
            val matched = names.filter { n -> raw.contains(n) }.maxByOrNull { it.length }
            if (matched != null) Triple(app, matched, matched.length) else null
        }.sortedByDescending { it.third }
        val target = candidates.firstOrNull() ?: return false
        val app = target.first
        var query = raw.replace(target.second, " ")
        actionWords.sortedByDescending { it.length }.forEach { word ->
            query = query.replace(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])"), " ")
        }
        query = norm(query)
        if (query.isBlank()) {
            launch(app)
            return true
        }

        val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage(app.packageName)
            putExtra(android.app.SearchManager.QUERY, query)
        }
        val canSearch = searchIntent.resolveActivity(packageManager) != null
        if (canSearch) {
            try {
                startActivity(searchIntent)
                status.text = "Searching ${app.label} for '$query'. Choose the result in the app."
                return true
            } catch (_: Exception) { }
        }
        launch(app)
        status.text = "${app.label} opened. Search for '$query' inside the app; this app does not expose a standard external search command."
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
        if (speech == null) speech=SpeechRecognizer.createSpeechRecognizer(this)
        speech?.setRecognitionListener(object: android.speech.RecognitionListener {
            override fun onReadyForSpeech(p:Bundle?) { status.text="Listening…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v:Float) {}
            override fun onBufferReceived(b:ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e:Int) { status.text="I didn't catch that. Try again or type it." }
            override fun onResults(r:Bundle?) { val words=r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); val heard=words?.firstOrNull().orEmpty(); input.setText(""); handle(heard) }
            override fun onPartialResults(p:Bundle?) {}
            override fun onEvent(t:Int,p:Bundle?) {}
        })
        val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT,"Say an app name or command")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
            putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("en-IN","en-US","en-GB"))
        }
        speech?.startListening(i)
    }
    override fun onDestroy(){ speech?.destroy(); super.onDestroy() }
}