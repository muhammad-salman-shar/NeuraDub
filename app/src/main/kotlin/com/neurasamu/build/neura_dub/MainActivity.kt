package com.neurasamu.build.neura_dub

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.ui.SaMuDubAppRoot
import com.neurasamu.build.neura_dub.ui.theme.SaMuDubTheme
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val incomingTemplateLink = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.takeIf { it.isNotBlank() }?.let { incomingTemplateLink.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.dataString?.takeIf { it.isNotBlank() }?.let { incomingTemplateLink.value = it }
        CrashReporter.install(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4105)
            }
        }
        setContent {
            SaMuDubTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = StudioBg
                ) {
                    var crashText by remember { mutableStateOf(CrashReporter.readLastCrash(this)) }
                    var copied by remember { mutableStateOf(false) }

                    val activeCrash = crashText
                    if (activeCrash != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Last Crash Log",
                                color = StudioRose,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        CrashReporter.copyToClipboard(this@MainActivity, activeCrash)
                                        copied = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (copied) "Copied!" else "Copy Error",
                                        color = ComposeColor.Black,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        CrashReporter.clearLastCrash(this@MainActivity)
                                        crashText = null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Open App", color = ComposeColor.White)
                                }
                            }
                            Text(
                                text = activeCrash,
                                color = ComposeColor(0xFFE5E7EB),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ComposeColor(0xFF141418))
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    } else {
                        SaMuDubAppRoot(
                            incomingTemplatePayload = incomingTemplateLink.value,
                            onConsumeIncomingTemplatePayload = { incomingTemplateLink.value = null }
                        )
                    }
                }
            }
        }
    }
}
