package com.jarvis.kh.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.kh.core.*

@Composable
fun GodSettingsDeck(
    dna: GodModeDna,
    godEngine: GodModeEngine,
    voiceStudio: CustomVoiceStudio,
    driveSync: CloudDriveSyncEngine,
    vault: SecurityVaultEngine,
    apiSlots: List<CloudApiSlot>,
    onSaveApiSlots: (List<CloudApiSlot>) -> Unit,
    onSelectSystemVoice: (VoiceModulePack) -> Unit,
    onSpeakTest: (String) -> Unit,
    onLog: (String) -> Unit
) {
    val primary = parseHexColor(dna.primaryHex, Color(0xFF00E5FF))
    val card = parseHexColor(dna.cardHex, Color(0xFF0B1324))
    val accent = parseHexColor(dna.accentHex, Color(0xFFFF9100))
    val danger = parseHexColor(dna.dangerHex, Color(0xFFFF3D57))
    val textCol = parseHexColor(dna.textPrimaryHex, Color.White)

    var subCategory by remember { mutableIntStateOf(0) }
    val categories = listOf("1. IDENTITY & UI", "2. VOICE MODS", "3. AUTO API", "4. HUD & HW", "5. GUARD", "6. DRIVE & DNA")

    val drivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            driveSync.saveDriveTreeUri(uri)
            onLog("Google Drive / Cloud Folder connected successfully, Sir!")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            categories.forEachIndexed { idx, title ->
                FilterChip(
                    selected = subCategory == idx,
                    onClick = { subCategory = idx },
                    label = { Text(title, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = Color.Black, containerColor = card, labelColor = primary)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when (subCategory) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, accent)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("APP IDENTITY, NAME, PHOTO & TAB NAMES (EVERY INCH)", color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            OutlinedTextField(value = dna.appTitleText, onValueChange = { godEngine.updateDna(dna.copy(appTitleText = it)) }, label = { Text("Top OS Header Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.assistantName, onValueChange = { godEngine.updateDna(dna.copy(assistantName = it)) }, label = { Text("AI Assistant Sender Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.tab0Name, onValueChange = { godEngine.updateDna(dna.copy(tab0Name = it)) }, label = { Text("Tab 1 Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.tab1Name, onValueChange = { godEngine.updateDna(dna.copy(tab1Name = it)) }, label = { Text("Tab 2 Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.tab2Name, onValueChange = { godEngine.updateDna(dna.copy(tab2Name = it)) }, label = { Text("Tab 3 Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.tab3Name, onValueChange = { godEngine.updateDna(dna.copy(tab3Name = it)) }, label = { Text("Tab 4 Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                            Text("Custom Avatar / Logo Image (/sdcard/JARVIS_KH/*.png|jpg):", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                godEngine.listImagesInRoot().forEach { img ->
                                    OutlinedButton(onClick = { godEngine.updateDna(dna.copy(avatarImageFile = img)) }) {
                                        Text(img, color = if (dna.avatarImageFile == img) accent else textCol, fontSize = 9.sp)
                                    }
                                }
                            }
                            Text("Background Wallpaper Image (/sdcard/JARVIS_KH/*.png|jpg):", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                godEngine.listImagesInRoot().forEach { wp ->
                                    OutlinedButton(onClick = { godEngine.updateDna(dna.copy(wallpaperFile = wp)) }) {
                                        Text(wp, color = if (dna.wallpaperFile == wp) accent else textCol, fontSize = 9.sp)
                                    }
                                }
                            }
                            Text("Wallpaper Opacity: ${(dna.wallpaperAlpha * 100).toInt()}%", color = textCol, fontSize = 10.sp)
                            Slider(value = dna.wallpaperAlpha, onValueChange = { godEngine.updateDna(dna.copy(wallpaperAlpha = it)) }, valueRange = 0.05f..0.85f)
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, primary)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ATOMIC COLORS & GEOMETRY", color = primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            OutlinedTextField(value = dna.primaryHex, onValueChange = { godEngine.updateDna(dna.copy(primaryHex = it)) }, label = { Text("Primary Neon HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.secondaryHex, onValueChange = { godEngine.updateDna(dna.copy(secondaryHex = it)) }, label = { Text("Secondary Glow HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.bgHex, onValueChange = { godEngine.updateDna(dna.copy(bgHex = it)) }, label = { Text("Background Void HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.cardHex, onValueChange = { godEngine.updateDna(dna.copy(cardHex = it)) }, label = { Text("Card Surface HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.textPrimaryHex, onValueChange = { godEngine.updateDna(dna.copy(textPrimaryHex = it)) }, label = { Text("Primary Text HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.accentHex, onValueChange = { godEngine.updateDna(dna.copy(accentHex = it)) }, label = { Text("Accent / Mic HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = dna.dangerHex, onValueChange = { godEngine.updateDna(dna.copy(dangerHex = it)) }, label = { Text("Alert / Shield HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("Corner Radius: ${dna.cornerRadiusDp.toInt()}dp", color = textCol, fontSize = 10.sp)
                            Slider(value = dna.cornerRadiusDp, onValueChange = { godEngine.updateDna(dna.copy(cornerRadiusDp = it)) }, valueRange = 0f..32f)
                            Text("Border Width: ${"%.1f".format(dna.borderWidthDp)}dp", color = textCol, fontSize = 10.sp)
                            Slider(value = dna.borderWidthDp, onValueChange = { godEngine.updateDna(dna.copy(borderWidthDp = it)) }, valueRange = 0f..4f)
                            Text("Font Scale: ${"%.2f".format(dna.fontScale)}x", color = textCol, fontSize = 10.sp)
                            Slider(value = dna.fontScale, onValueChange = { godEngine.updateDna(dna.copy(fontScale = it)) }, valueRange = 0.75f..1.55f)
                            Text("Font Module (/sdcard/JARVIS_KH/fonts/*.ttf):", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                godEngine.listExternalFonts().forEach { fontName ->
                                    OutlinedButton(onClick = { godEngine.updateDna(dna.copy(selectedFontFile = fontName)) }) {
                                        Text(fontName, color = if (dna.selectedFontFile == fontName) accent else textCol, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val voicePacks by godEngine.voicePacks.collectAsState()
                var clipName by remember { mutableStateOf("sir_ready") }
                var isRecording by remember { mutableStateOf(false) }
                var extName by remember { mutableStateOf("Custom External Voice") }
                var extLocale by remember { mutableStateOf("en-IN") }
                var extUrl by remember { mutableStateOf("") }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, accent)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("🎙️ RECORD YOUR OWN VOICE MODULE", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                OutlinedTextField(value = clipName, onValueChange = { clipName = it }, label = { Text("Voice Clip Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        if (!isRecording) { onLog(voiceStudio.startRecordingClip(clipName)); isRecording = true }
                                        else { onLog(voiceStudio.stopRecordingClip()); isRecording = false; godEngine.reloadAllVoiceModules(voicePacks.filter { it.sourceType == "SYSTEM_TTS" }) }
                                    }, colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) danger else primary)) {
                                        Text(if (isRecording) "⏹️ STOP & SAVE" else "⏺️ RECORD MY VOICE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                    OutlinedButton(onClick = { onSpeakTest("Voice module calibration active, Sir.") }) { Text("🔊 TEST", color = primary, fontSize = 10.sp) }
                                }
                                Text("Pitch: ${"%.2f".format(dna.voicePitch)} | Speed: ${"%.2f".format(dna.voiceRate)}", color = textCol, fontSize = 10.sp)
                                Slider(value = dna.voicePitch, onValueChange = { godEngine.updateDna(dna.copy(voicePitch = it)) }, valueRange = 0.5f..1.6f)
                                Slider(value = dna.voiceRate, onValueChange = { godEngine.updateDna(dna.copy(voiceRate = it)) }, valueRange = 0.5f..1.8f)
                            }
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, primary)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("➕ ADD EXTERNAL VOICE MODULE (.jvoice.json / Remote TTS)", color = primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                OutlinedTextField(value = extName, onValueChange = { extName = it }, label = { Text("Module Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = extLocale, onValueChange = { extLocale = it }, label = { Text("Locale (en-IN / hi-IN / en-GB)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = extUrl, onValueChange = { extUrl = it }, label = { Text("Optional External TTS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Button(onClick = {
                                    onLog(godEngine.installExternalVoiceModule(extName, extLocale, dna.voicePitch, dna.voiceRate, extUrl))
                                    godEngine.reloadAllVoiceModules(voicePacks.filter { it.sourceType == "SYSTEM_TTS" })
                                }, colors = ButtonDefaults.buttonColors(containerColor = primary)) { Text("INSTALL VOICE MODULE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp) }
                            }
                        }
                    }
                    items(voicePacks) { vp ->
                        val active = dna.activeVoiceId == vp.id
                        Surface(shape = RoundedCornerShape(8.dp), color = card, border = BorderStroke(1.dp, if (active) accent else primary.copy(alpha = 0.35f))) {
                            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(vp.name, color = if (active) accent else textCol, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text("${vp.sourceType} • ${vp.locale}", color = Color.Gray, fontSize = 9.sp)
                                }
                                Button(onClick = {
                                    godEngine.updateDna(dna.copy(activeVoiceId = vp.id, voicePitch = vp.pitch, voiceRate = vp.rate))
                                    onSelectSystemVoice(vp)
                                    if (vp.clipPath.isNotEmpty()) voiceStudio.playClip(java.io.File(vp.clipPath))
                                    else onSpeakTest("Voice switched to ${vp.name}, Sir.")
                                }, colors = ButtonDefaults.buttonColors(containerColor = if (active) accent else primary)) {
                                    Text(if (active) "ACTIVE" else "EQUIP", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                var rawApiKey by remember { mutableStateOf("") }
                var optionalModel by remember { mutableStateOf("") }
                val detected = remember(rawApiKey) { if (rawApiKey.isBlank()) null else HybridBrainRouter.autoDetectProvider(rawApiKey) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, primary)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("UNIVERSAL AUTO-DETECT API VAULT", color = primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                OutlinedTextField(value = rawApiKey, onValueChange = { rawApiKey = it }, label = { Text("Paste Any API Key Here") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                if (detected != null) Text("⚡ Auto-Detected: ${detected.first} | Model: ${detected.second}", color = accent, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                OutlinedTextField(value = optionalModel, onValueChange = { optionalModel = it }, label = { Text("Optional Custom Model Override") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Button(onClick = {
                                    if (rawApiKey.isNotBlank()) {
                                        val (prov, defModel, defUrl) = HybridBrainRouter.autoDetectProvider(rawApiKey)
                                        onSaveApiSlots(apiSlots + CloudApiSlot(prov, optionalModel.ifBlank { defModel }, rawApiKey.trim(), defUrl))
                                        rawApiKey = ""; optionalModel = ""
                                        onLog("Auto-detected & encrypted $prov API slot!")
                                    }
                                }, colors = ButtonDefaults.buttonColors(containerColor = primary)) { Text("AUTO-DETECT & SAVE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp) }
                            }
                        }
                    }
                    items(apiSlots) { s ->
                        Surface(shape = RoundedCornerShape(8.dp), color = card, border = BorderStroke(1.dp, primary.copy(alpha = 0.4f))) {
                            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${s.provider} • ${s.model}", color = primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text("Key: ${s.apiKey.take(8)}•••••• (AES-256)", color = Color.Gray, fontSize = 9.sp)
                                }
                                TextButton(onClick = { onSaveApiSlots(apiSlots.filterNot { it == s }) }) { Text("REMOVE", color = danger, fontSize = 9.sp) }
                            }
                        }
                    }
                }
            }

            3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, primary)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("ARC REACTOR, HUD & HUMAN PERSONA", color = primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("Reactor Size: ${dna.reactorSizeDp.toInt()}dp | Speed: ${dna.reactorSpeedMs}ms", color = textCol, fontSize = 10.sp)
                            Slider(value = dna.reactorSizeDp, onValueChange = { godEngine.updateDna(dna.copy(reactorSizeDp = it)) }, valueRange = 28f..110f)
                            Slider(value = dna.reactorSpeedMs.toFloat(), onValueChange = { godEngine.updateDna(dna.copy(reactorSpeedMs = it.toInt())) }, valueRange = 800f..9000f)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Show Header Bar", color = textCol, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(checked = dna.showHeaderTelemetry, onCheckedChange = { godEngine.updateDna(dna.copy(showHeaderTelemetry = it)) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Show Arc Reactor / Avatar Card", color = textCol, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(checked = dna.showArcReactor, onCheckedChange = { godEngine.updateDna(dna.copy(showArcReactor = it)) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Show Quick Action Chips", color = textCol, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(checked = dna.showQuickActionBar, onCheckedChange = { godEngine.updateDna(dna.copy(showQuickActionBar = it)) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto-Speak Replies", color = textCol, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(checked = dna.speakRepliesAuto, onCheckedChange = { godEngine.updateDna(dna.copy(speakRepliesAuto = it)) })
                            }
                            OutlinedTextField(value = dna.systemPersonaPrompt, onValueChange = { godEngine.updateDna(dna.copy(systemPersonaPrompt = it)) }, label = { Text("Human Persona System Prompt") }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            4 -> {
                val apps by vault.installedApps.collectAsState()
                val logs by vault.auditLogs.collectAsState()
                var q by remember { mutableStateOf("") }
                val filtered = remember(apps, q) { if (q.isBlank()) apps else apps.filter { it.appName.contains(q, true) || it.packageName.contains(q, true) } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    item { OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text("Search installed apps (${apps.size})...", fontSize = 11.sp) }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    items(filtered.take(50)) { a ->
                        Surface(shape = RoundedCornerShape(8.dp), color = card, border = BorderStroke(1.dp, if (a.isSensitiveFinancialOrOtp) danger else primary.copy(alpha = 0.35f))) {
                            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(a.appName + if (a.isSensitiveFinancialOrOtp) " [OTP/PAY SHIELD]" else "", color = if (a.isSensitiveFinancialOrOtp) danger else textCol, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text(a.packageName, color = Color.Gray, fontSize = 9.sp)
                                }
                                Switch(checked = a.accessGranted, onCheckedChange = { vault.setAppAccess(a.packageName, it) })
                            }
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(8.dp), color = card, border = BorderStroke(1.dp, primary.copy(alpha = 0.4f))) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("SHA-256 TAMPER-EVIDENT AUDIT CHAIN", color = primary, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                logs.take(8).forEach { Text(it, color = Color.Gray, fontSize = 8.sp) }
                            }
                        }
                    }
                }
            }

            else -> {
                var exportName by remember { mutableStateOf("my_god_os_v1") }
                var importJson by remember { mutableStateOf("") }
                val connectedDrive = remember { driveSync.getSavedDriveTreeUri() }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, accent)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("☁️ GOOGLE DRIVE & CLOUD FOLDER SYNC MODULE", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(if (connectedDrive.isBlank()) "Status: Not Connected" else "Status: Connected ($connectedDrive)", color = textCol, fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { drivePicker.launch(null) }, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                                        Text("CONNECT GOOGLE DRIVE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                    Button(onClick = { onLog(driveSync.syncAllToConnectedDrive()) }, colors = ButtonDefaults.buttonColors(containerColor = primary)) {
                                        Text("SYNC ALL DATA NOW", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = card, border = BorderStroke(dna.borderWidthDp.dp, primary)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("EXPORT / IMPORT COMPLETE APP DNA (.jgod.json)", color = primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                OutlinedTextField(value = exportName, onValueChange = { exportName = it }, label = { Text("DNA File Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onLog(godEngine.exportDnaToFile(exportName)) }, colors = ButtonDefaults.buttonColors(containerColor = primary)) {
                                        Text("EXPORT DNA", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    }
                                    OutlinedButton(onClick = { godEngine.resetToDefault(); onLog("Reset to Default DNA.") }, border = BorderStroke(1.dp, danger)) {
                                        Text("RESET UI", color = danger, fontSize = 10.sp)
                                    }
                                }
                                OutlinedTextField(value = importJson, onValueChange = { importJson = it }, label = { Text("Paste .jgod.json to Morph Entire App") }, modifier = Modifier.fillMaxWidth())
                                Button(onClick = { if (importJson.isNotBlank()) onLog(godEngine.importDnaFromJson(importJson)) }, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                                    Text("APPLY IMPORTED DNA", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
