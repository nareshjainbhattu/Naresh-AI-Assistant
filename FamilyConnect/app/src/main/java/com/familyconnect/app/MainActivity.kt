package com.familyconnect.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF173D72)
private val Pale = Color(0xFFF3F6FB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FamilyConnectScreen { kind ->
                Toast.makeText(
                    this,
                    "$kind calling is not active yet. Secure Firebase and WebRTC setup is still required.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

private data class FamilyMember(val name: String, val relation: String, val initials: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FamilyConnectScreen(onCall: (String) -> Unit) {
    val members = listOf(
        FamilyMember("Family Admin", "Admin", "A"),
        FamilyMember("Member 2", "Family member", "2"),
        FamilyMember("Member 3", "Family member", "3"),
        FamilyMember("Member 4", "Family member", "4"),
        FamilyMember("Member 5", "Family member", "5")
    )
    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, background = Pale)) {
        Scaffold(
            containerColor = Pale,
            topBar = {
                CenterAlignedTopAppBar(title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Family Connect", fontWeight = FontWeight.Bold)
                        Text("Private family space", fontSize = 11.sp, color = Color.Gray)
                    }
                })
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Navy)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Your family, one tap away", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Voice and video calling over the internet", color = Color.White.copy(alpha = .85f))
                            Text("5 private member slots", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    Text("Family members", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Navy)
                    Text("Member names can be set during secure family setup.", fontSize = 12.sp, color = Color.Gray)
                }
                items(members) { member ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(46.dp).background(Color(0xFFE4ECF8), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(member.initials, color = Navy, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(member.name, fontWeight = FontWeight.SemiBold)
                                Text(member.relation, color = Color.Gray, fontSize = 12.sp)
                            }
                            IconButton(onClick = { onCall("Voice") }) {
                                Icon(Icons.Default.Call, contentDescription = "Voice call", tint = Navy)
                            }
                            IconButton(onClick = { onCall("Video") }) {
                                Icon(Icons.Default.VideoCall, contentDescription = "Video call", tint = Navy)
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { onCall("Group") },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.VideoCall, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start family group call")
                    }
                }
                item {
                    Text("Setup status: Preview", color = Color(0xFF9A5B00), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text(
                        "Calling is not active yet. Firebase project, member authentication, call signaling, push notifications and TURN connectivity must be configured and tested before this app can place real calls.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}
