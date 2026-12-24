package site.taagc.lahika

import android.widget.Toast
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.taagc.lahika.agent.PhoneActionExecutor
import site.taagc.lahika.agent.AgentCommandRouter
import site.taagc.lahika.agent.AgentPlanningEngine
import site.taagc.lahika.agent.AgentPlan
import site.taagc.lahika.agent.PlanStatus
import site.taagc.lahika.social.SocialAppCatalog
import site.taagc.lahika.learning.ActionLearningStore
import site.taagc.lahika.learning.UsageLearningStore
import site.taagc.lahika.learning.RoutineSuggestionEngine
import site.taagc.lahika.learning.PersonalKnowledgeStore
import site.taagc.lahika.ai.AiInferenceCoordinator
import site.taagc.lahika.ai.AiRuntimeStatus
import site.taagc.lahika.ai.LocalModelManager
import site.taagc.lahika.ai.LiteRtLmModelProvider
import kotlinx.coroutines.launch

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF102238)
private val Gold = Color(0xFFE3BD70)
private val Muted = Color(0xFF9BAFC5)
private val Green = Color(0xFF8BE0B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Gold,
                background = Navy,
                surface = Panel,
                onPrimary = Navy,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                LahikaDashboard()
            }
        }
    }
}

@Composable
private fun LahikaDashboard() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("lahika_preferences", Context.MODE_PRIVATE)
    }
    var autonomous by remember {
        mutableStateOf(preferences.getBoolean("autonomous_mode", true))
    }
    var command by remember { mutableStateOf("") }
    var commandResult by remember { mutableStateOf("Try a simple command such as “open WhatsApp”.") }
    var taskPlan by remember { mutableStateOf<AgentPlan?>(null) }
    var learningEnabled by remember { mutableStateOf(ActionLearningStore.isEnabled(context)) }
    var usageAccess by remember { mutableStateOf(UsageLearningStore.hasAccess(context)) }
    var usageItems by remember { mutableStateOf(UsageLearningStore.today(context)) }
    var routineSuggestions by remember { mutableStateOf(RoutineSuggestionEngine.generate(context)) }
    var knowledgeDraft by remember { mutableStateOf("") }
    var personalKnowledge by remember { mutableStateOf(PersonalKnowledgeStore.list(context)) }
    var knowledgeMessage by remember { mutableStateOf("Only notes you explicitly save are remembered.") }
    var aiSnapshot by remember { mutableStateOf(AiInferenceCoordinator.snapshot()) }
    var selectedModel by remember { mutableStateOf(LocalModelManager.selected(context)) }
    var modelMessage by remember { mutableStateOf("No local model file selected.") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiAnswer by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(selectedModel?.uri) {
        val artifact = selectedModel
        if (artifact != null) {
            aiBusy = true
            modelMessage = "Copying model into private storage and initializing LiteRT-LM..."
            AiInferenceCoordinator.resetProvider()
            aiSnapshot = AiInferenceCoordinator.snapshot()
            try {
                val provider = LiteRtLmModelProvider.load(context, artifact.uri, artifact.displayName)
                AiInferenceCoordinator.attachProvider(provider)
                aiSnapshot = AiInferenceCoordinator.snapshot()
                modelMessage = "Model loaded and initialized on this device. Local inference is ready."
            } catch (error: Exception) {
                AiInferenceCoordinator.reportLoadError(error.message ?: "Model initialization failed.")
                aiSnapshot = AiInferenceCoordinator.snapshot()
                modelMessage = error.message ?: "Could not initialize this model on this device."
            } finally {
                aiBusy = false
            }
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                selectedModel = LocalModelManager.register(context, uri)
                modelMessage = "Compatible model selected. LiteRT-LM will initialize it now."
                aiSnapshot = AiInferenceCoordinator.snapshot()
            } catch (error: Exception) {
                modelMessage = error.message ?: "Could not register this model file."
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                command = spoken
                commandResult = "Voice command captured. Review it, then tap Run approved command."
            } else {
                commandResult = "No speech was recognized. Try again."
            }
        } else {
            commandResult = "Voice input was cancelled or unavailable."
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("LAHIKA", color = Gold, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("PERSONAL EDGE AI", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                }
                Text("TAAGC", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(18.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("AUTONOMOUS MODE", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (autonomous) "Enabled • permission boundaries active" else "Disabled • manual operation",
                                color = Muted,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = autonomous,
                            onCheckedChange = {
                                autonomous = it
                                preferences.edit().putBoolean("autonomous_mode", it).apply()
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Lahika can launch approved apps and open phone tools independently. Calls, messages, purchases, posts and other sensitive actions must remain under your control or require confirmation.",
                        color = Color.White,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle("COMMAND LAHIKA")
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tell Lahika what to do") },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command for Lahika")
                    }
                    try {
                        speechLauncher.launch(speechIntent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        commandResult = "No compatible speech recognition service is available on this device."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)
            ) { Text("Speak a command") }
            Text(
                "Voice recognition is started only when you tap this button. Review the recognized text before running it.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 14.sp
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    commandResult = try {
                        AgentCommandRouter.execute(context, command, autonomous)
                    } catch (error: Exception) {
                        "I couldn't complete that action: ${error.localizedMessage ?: "Android did not open the requested screen."}"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
            ) {
                Text("Run approved command", fontWeight = FontWeight.Bold)
            }
            Text(commandResult, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { taskPlan = AgentPlanningEngine.plan(command) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)
            ) { Text("Plan this task first") }
            taskPlan?.let { plan ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("TASK PLAN · " + plan.status.name.replace("_", " "), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(plan.summary, color = Color.White, fontSize = 11.sp)
                        plan.steps.forEachIndexed { index, step ->
                            Spacer(Modifier.height(8.dp))
                            Text((index + 1).toString() + ". " + step.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(step.detail, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                            Text("Risk: " + step.risk.name, color = if (step.risk == site.taagc.lahika.agent.ActionRisk.LOW) Green else Gold, fontSize = 9.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(plan.explanation, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                        if (plan.status == PlanStatus.READY) {
                            Text("This plan is a preview. To run it, use the approved command button above.", color = Green, fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("ACTION LEARNING & MEMORY")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Learn from my actions (${ActionLearningStore.count(context)} saved)", color = Color.White, fontSize = 11.sp)
                Switch(checked = learningEnabled, onCheckedChange = { learningEnabled = it; ActionLearningStore.setEnabled(context, it) })
            }
            Text("Lahika stores action labels and outcomes locally. It never stores message text, passwords, contacts or raw typed commands. Recent records:", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            ActionLearningStore.insights(context).forEach { insight ->
                Text(insight.title + ": " + insight.detail, color = Gold, fontSize = 10.sp, lineHeight = 15.sp)
            }
            ActionLearningStore.recent(context, 5).forEach { event -> Text("${event.time} · ${event.action} · ${event.outcome}", color = Muted, fontSize = 10.sp) }
            Button(onClick = { ActionLearningStore.clear(context) }, colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)) { Text("Clear learned action history") }
            Spacer(Modifier.height(20.dp))
            SectionTitle("PERSONAL KNOWLEDGE")
            Text(
                "Save facts, preferences and instructions you explicitly want Lahika to remember. These notes stay on this device; do not save passwords, PINs, OTPs or API keys.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            OutlinedTextField(
                value = knowledgeDraft,
                onValueChange = { knowledgeDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("A fact or preference to remember") },
                minLines = 2,
                maxLines = 4
            )
            Button(
                onClick = {
                    val saved = PersonalKnowledgeStore.add(context, knowledgeDraft)
                    knowledgeMessage = if (saved) {
                        knowledgeDraft = ""
                        personalKnowledge = PersonalKnowledgeStore.list(context)
                        "Saved locally. Lahika can use this note as future AI context."
                    } else {
                        "Not saved. Use 2–500 characters, avoid secrets, and check the 200-note limit."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
            ) { Text("Save to Lahika memory") }
            Text(knowledgeMessage, color = Muted, fontSize = 10.sp)
            Text(personalKnowledge.size.toString() + " saved notes", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            personalKnowledge.forEach { note ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(note.text, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                PersonalKnowledgeStore.delete(context, note.id)
                                personalKnowledge = PersonalKnowledgeStore.list(context)
                                knowledgeMessage = "Note deleted."
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Gold)
                        ) { Text("Delete") }
                    }
                }
            }
            if (personalKnowledge.isNotEmpty()) {
                Button(
                    onClick = {
                        PersonalKnowledgeStore.clear(context)
                        personalKnowledge = emptyList()
                        knowledgeMessage = "All personal notes cleared from this device."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)
                ) { Text("Clear all personal notes") }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("WHOLE-PHONE APP USAGE LEARNING")
            Text(
                "Optional Android Usage Access lets Lahika learn which apps you use and for how long. It cannot read screens, messages, passwords, keystrokes or notification content.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (usageAccess) "Usage Access: enabled" else "Usage Access: not enabled",
                color = if (usageAccess) Green else Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { UsageLearningStore.openAccessSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)
            ) { Text("Open Android Usage Access settings") }
            Button(
                onClick = {
                    usageAccess = UsageLearningStore.hasAccess(context)
                    usageItems = UsageLearningStore.today(context)
                    routineSuggestions = RoutineSuggestionEngine.generate(context)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
            ) { Text("Refresh app-usage patterns") }
            if (usageAccess) {
                if (usageItems.isEmpty()) {
                    Text("No app-usage summary is available yet. Use your phone, then refresh.", color = Muted, fontSize = 10.sp)
                } else {
                    usageItems.forEach { item ->
                        Text(item.appName + " · " + item.foregroundMinutes + " min", color = Muted, fontSize = 11.sp)
                    }
                }
            } else {
                Text("This feature stays off until you grant access in Android settings.", color = Muted, fontSize = 10.sp)
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("SUGGESTED PERSONAL ROUTINES")
            Text(
                "Lahika looks for repeated patterns and proposes shortcuts. Nothing in this section runs automatically.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { routineSuggestions = RoutineSuggestionEngine.generate(context) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold)
            ) { Text("Analyse patterns and suggest routines") }
            if (routineSuggestions.isEmpty()) {
                Text("No routine suggestions yet. Record more actions or enable optional Usage Access.", color = Muted, fontSize = 10.sp)
            } else {
                routineSuggestions.forEach { suggestion ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Panel),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(suggestion.title, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(suggestion.reason, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                            Text(suggestion.proposedRoutine, color = Color.White, fontSize = 10.sp, lineHeight = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("PHONE CONTROL")
            Text(
                "Shortcuts use Android system screens. Lahika does not silently place calls, send texts or change protected settings.",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            ActionGrid {
                ActionButton("Open dialer") { PhoneActionExecutor.openDialer(context) }
                ActionButton("Compose SMS") { PhoneActionExecutor.composeSms(context) }
                ActionButton("Open camera") { PhoneActionExecutor.openCamera(context) }
                ActionButton("Wi-Fi settings") { PhoneActionExecutor.openWifiSettings(context) }
                ActionButton("Device settings") { PhoneActionExecutor.openDeviceSettings(context) }
                ActionButton("Notification access") { PhoneActionExecutor.openNotificationAccessSettings(context) }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("SOCIAL ACCOUNTS")
            Text(
                "Open an installed social app. Direct account automation will be added through official provider authorization; passwords will not be collected by Lahika.",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialAppCatalog.apps.forEach { app ->
                    Button(
                        onClick = {
                            val opened = PhoneActionExecutor.launchApp(context, app.packageName)
                            if (!opened) {
                                Toast.makeText(context, "${app.name} is not installed.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Panel,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Open ${app.name}", modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("AI MODEL & INFERENCE STATUS")
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(15.dp)) {
                    val aiStatusLabel = when (aiSnapshot.status) {
                        AiRuntimeStatus.READY -> "Ready"
                        AiRuntimeStatus.GENERATING -> "Generating"
                        AiRuntimeStatus.ERROR -> "Error"
                        AiRuntimeStatus.UNAVAILABLE -> "Unavailable"
                        AiRuntimeStatus.NOT_CONFIGURED -> "Not configured"
                    }
                    val aiStatusColor = if (aiSnapshot.status == AiRuntimeStatus.READY) Green else Gold
                    StatusLine("AI runtime", aiStatusLabel, aiStatusColor)
                    StatusLine("Provider", aiSnapshot.providerName, Muted)
                    Text(aiSnapshot.detail, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("LOCAL MODEL FILE", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (selectedModel == null) {
                        Text("No model artifact selected.", color = Muted, fontSize = 10.sp)
                    } else {
                        Text(selectedModel!!.displayName, color = Color.White, fontSize = 11.sp)
                        Text(
                            selectedModel!!.format + " · " + LocalModelManager.formatSize(selectedModel!!.sizeBytes),
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                    Text(modelMessage, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                    Button(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Gold)
                    ) { Text("Select on-device model file") }
                    if (selectedModel != null) {
                        Button(
                            onClick = {
                                LocalModelManager.clear(context)
                                selectedModel = null
                                AiInferenceCoordinator.resetProvider()
                                aiSnapshot = AiInferenceCoordinator.snapshot()
                                modelMessage = "Selected model reference cleared."
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Muted)
                        ) { Text("Remove selected model") }
                    }
                    Text(
                        "LAHIKA currently loads .litertlm models with Google's LiteRT-LM runtime. Other formats are rejected until their own runtime is integrated.",
                        color = Muted,
                        fontSize = 9.sp,
                        lineHeight = 14.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Ask your local AI model") },
                        minLines = 2,
                        maxLines = 4
                    )
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                aiBusy = true
                                aiAnswer = ""
                                try {
                                    val response = AiInferenceCoordinator.generate(context, aiPrompt)
                                    aiAnswer = response.text
                                    aiSnapshot = AiInferenceCoordinator.snapshot()
                                } catch (error: Exception) {
                                    aiAnswer = error.message ?: "Local inference failed."
                                    aiSnapshot = AiInferenceCoordinator.snapshot()
                                } finally {
                                    aiBusy = false
                                }
                            }
                        },
                        enabled = !aiBusy && aiSnapshot.status == AiRuntimeStatus.READY && aiPrompt.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                    ) { Text(if (aiBusy) "Loading / generating..." else "Generate on this device") }
                    if (aiAnswer.isNotBlank()) {
                        Text("LAHIKA RESPONSE", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(aiAnswer, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    Text(
                        "Model output is informational only. It cannot execute phone actions or social-account actions directly.",
                        color = Muted,
                        fontSize = 9.sp,
                        lineHeight = 14.sp
                    )
                    Button(
                        onClick = { aiSnapshot = AiInferenceCoordinator.snapshot() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Gold)
                    ) { Text("Refresh AI readiness") }
                    Spacer(Modifier.height(8.dp))
                    StatusLine("Phone action framework", "Initial tools ready", Green)
                    StatusLine("Social app launcher", "Ready", Green)
                    StatusLine("Notification listener", "Enable in Android settings", Gold)
                    StatusLine("Official social APIs", "Not connected", Gold)
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "LAHIKA • PRIVATE INTELLIGENCE • CONTROLLED AUTONOMY",
                color = Muted,
                fontSize = 9.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun ActionGrid(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val context = LocalContext.current
    Button(
        onClick = {
            onClick()
            ActionLearningStore.record(context, label, "triggered")
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Color.White)
    ) {
        Text(label, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun StatusLine(label: String, status: String, statusColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 11.sp)
        Text(status, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}
