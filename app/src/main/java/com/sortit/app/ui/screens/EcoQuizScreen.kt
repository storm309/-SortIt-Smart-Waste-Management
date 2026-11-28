@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sortit.app.data.local.SessionManager
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary

data class QuizQuestion(
    val id: Int,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val campusContext: String
)

val campusQuizQuestions = listOf(
    QuizQuestion(
        id = 1,
        question = "You finished a pizza at Uni-Street. The top lid is clean cardboard, but the bottom is soaked with grease. Where does the greasy bottom go?",
        options = listOf(
            "Blue Clean Paper & Recyclable Bin",
            "Green Compost / Food Waste Bin",
            "Red Tech / E-Waste Hub",
            "Yellow Hazardous Receptacle"
        ),
        correctIndex = 1,
        explanation = "Food grease and oil saturate paper fibers and cannot be washed out during recycling, contaminating entire batches of clean paper.",
        campusContext = "Uni-Street Cafeteria & Food Kiosks"
    ),
    QuizQuestion(
        id = 2,
        question = "Your wireless mouse AAA batteries died in the Block 34 Coding Lab. Where should they be deposited?",
        options = listOf(
            "General plastic bin in the hallway",
            "Red E-Waste Station at Block 38 Hub",
            "Green cafeteria compost bin",
            "Discard in classroom wastebasket"
        ),
        correctIndex = 1,
        explanation = "Batteries contain toxic heavy metals and present severe fire hazards if compacted with general garbage. Use designated red campus e-waste bins.",
        campusContext = "Block 34 CSE Labs & Block 38 Tech Hub"
    ),
    QuizQuestion(
        id = 3,
        question = "Can single-use paper coffee cups from campus cafeterias go directly into the Paper Recycling Hub?",
        options = listOf(
            "Yes, all paper cups are 100% recyclable",
            "No, most paper cups have an inner polyethylene plastic liner",
            "Only if the beverage was lukewarm",
            "Yes, if the plastic lid remains attached"
        ),
        correctIndex = 1,
        explanation = "Coffee cups feature a thin fused plastic lining to prevent leaking, which requires specialized delamination facilities not present in standard paper recycling.",
        campusContext = "Central Library Nescafe & Uni-Mall Cafeterias"
    ),
    QuizQuestion(
        id = 4,
        question = "What should you do before discarding a PET soft drink bottle into the Blue Bin?",
        options = listOf(
            "Leave leftover soda inside for weight",
            "Empty liquid, rinse container, crush it, and screw cap back on",
            "Remove the label and burn it",
            "Throw it into the bushes"
        ),
        correctIndex = 1,
        explanation = "Rinsing prevents foul odors, sticky syrups, and pest attraction, while keeping caps attached ensures they are processed by recycling machinery.",
        campusContext = "Baldev Raj Mittal Unipolis Steps"
    ),
    QuizQuestion(
        id = 5,
        question = "A glass beaker cracked during an experiment in the Chemistry & Bio Lab. What is the correct campus protocol?",
        options = listOf(
            "Toss it quickly into the dry recycling bin",
            "Wrap securely in newspaper, label, and deposit in dedicated glassware bin",
            "Drop it into food waste compost",
            "Wash broken shards down the sink drain"
        ),
        correctIndex = 1,
        explanation = "Broken laboratory glass poses severe puncture hazards to campus sanitation workers and is made of borosilicate glass, which melts at higher temperatures than jar glass.",
        campusContext = "School of Bioengineering & Sciences"
    ),
    QuizQuestion(
        id = 6,
        question = "Expired prescription tablets and medical blister packs from the hostel should go into:",
        options = listOf(
            "Yellow Biohazard & Medical Waste at Uni-Hospital",
            "Blue Dry Recyclables",
            "Green Food Compost",
            "Hostel Quad lawn"
        ),
        correctIndex = 0,
        explanation = "Pharmaceuticals leach active chemical compounds into groundwater if landfilled. Return them to the Uni-Hospital healthcare disposal zone.",
        campusContext = "Hostel Quads (BH-1 to BH-7) & Uni-Hospital"
    ),
    QuizQuestion(
        id = 7,
        question = "Clean, flattened corrugated cardboard delivery boxes from Uni-Mall packages should be placed in:",
        options = listOf(
            "Blue / White Paper Recycling Hub",
            "Green Wet Compost Bin",
            "Yellow Medical Receptacle",
            "Red Electronics Bin"
        ),
        correctIndex = 0,
        explanation = "Corrugated cardboard has high-grade wood pulp fibers that can be re-pulped and recycled up to 7 times.",
        campusContext = "Uni-Mall Delivery Drop-off Station"
    ),
    QuizQuestion(
        id = 8,
        question = "Why is mixing organic food waste with clean recyclable paper considered the biggest campus segregation issue?",
        options = listOf(
            "It makes the bins look untidy only",
            "Gravy and liquids ruin dry paper fibers, rendering thousands of liters unrecyclable",
            "It has no real negative impact",
            "Recycling plants prefer wet paper"
        ),
        correctIndex = 1,
        explanation = "A single spill of dal or curry can spoil an entire 50-liter batch of clean recyclable study notes and exam papers, diverting them directly to landfill.",
        campusContext = "Campus Canteens & Food Courts"
    )
)

/**
 * Interactive Campus Waste Sorting Quiz & Trivia Challenge
 * Instant feedback, educational tips, score tracking & bonus eco-points reward
 */
@Composable
fun EcoQuizScreen(
    onBack: () -> Unit = {},
    onNavigateToLeaderboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    var currentQuestionIndex by remember { mutableStateOf(0) }
    var selectedOptionIndex by remember { mutableStateOf<Int?>(null) }
    var isSubmitted by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0) }
    var isQuizCompleted by remember { mutableStateOf(false) }
    var pointsAwarded by remember { mutableStateOf(false) }

    val question = campusQuizQuestions[currentQuestionIndex]
    val totalQuestions = campusQuizQuestions.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Campus Eco Quiz Master", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("Test your LPU waste segregation skills", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!isQuizCompleted) {
                // Progress Header
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Question ${currentQuestionIndex + 1} of $totalQuestions",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SortItPrimary
                            )
                            Surface(
                                color = SortItPrimary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Score: $score",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SortItPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (currentQuestionIndex + 1).toFloat() / totalQuestions },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = SortItPrimary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Text(
                            text = "📍 Campus Context: ${question.campusContext}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Question Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = question.question,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 24.sp
                        )

                        // Options
                        question.options.forEachIndexed { index, optionText ->
                            val isSelected = selectedOptionIndex == index
                            val isCorrect = question.correctIndex == index

                            val backgroundColor = when {
                                !isSubmitted && isSelected -> SortItPrimary.copy(alpha = 0.12f)
                                isSubmitted && isCorrect -> Color(0xFF10B981).copy(alpha = 0.15f)
                                isSubmitted && isSelected && !isCorrect -> Color(0xFFEF4444).copy(alpha = 0.15f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }

                            val borderColor = when {
                                !isSubmitted && isSelected -> SortItPrimary
                                isSubmitted && isCorrect -> Color(0xFF10B981)
                                isSubmitted && isSelected && !isCorrect -> Color(0xFFEF4444)
                                else -> Color.Transparent
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = backgroundColor,
                                border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isSubmitted) {
                                        selectedOptionIndex = index
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected || (isSubmitted && isCorrect)) SortItPrimary else Color.Gray.copy(alpha = 0.2f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = ('A' + index).toString(),
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected || (isSubmitted && isCorrect)) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        text = optionText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSubmitted) {
                                        if (isCorrect) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = "Correct", tint = Color(0xFF10B981))
                                        } else if (isSelected) {
                                            Icon(Icons.Default.Cancel, contentDescription = "Incorrect", tint = Color(0xFFEF4444))
                                        }
                                    }
                                }
                            }
                        }

                        // Explanation Callout
                        AnimatedVisibility(
                            visible = isSubmitted,
                            enter = fadeIn() + slideInVertically()
                        ) {
                            val isCorrectAnswer = selectedOptionIndex == question.correctIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCorrectAnswer) Color(0xFF10B981).copy(alpha = 0.1f) else Color(0xFFEF4444).copy(alpha = 0.08f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isCorrectAnswer) Color(0xFF10B981).copy(alpha = 0.3f) else Color(0xFFEF4444).copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            imageVector = if (isCorrectAnswer) Icons.Default.CheckCircle else Icons.Default.Info,
                                            contentDescription = null,
                                            tint = if (isCorrectAnswer) Color(0xFF047857) else Color(0xFFB91C1C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isCorrectAnswer) "Correct! +10 Points" else "Not quite right",
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCorrectAnswer) Color(0xFF047857) else Color(0xFFB91C1C),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    Text(
                                        text = question.explanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        // Bottom Action Button
                        if (!isSubmitted) {
                            Button(
                                onClick = {
                                    if (selectedOptionIndex == null) {
                                        Toast.makeText(context, "Please select an answer", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    isSubmitted = true
                                    if (selectedOptionIndex == question.correctIndex) {
                                        score++
                                    }
                                },
                                enabled = selectedOptionIndex != null,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Submit Answer", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (currentQuestionIndex + 1 < totalQuestions) {
                                        currentQuestionIndex++
                                        selectedOptionIndex = null
                                        isSubmitted = false
                                    } else {
                                        isQuizCompleted = true
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(
                                    text = if (currentQuestionIndex + 1 < totalQuestions) "Next Question ➔" else "See Quiz Results 🏆",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                // Quiz Completed Screen
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                        }

                        Text(
                            text = "Quiz Completed!",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = SortItPrimary
                        )

                        Text(
                            text = "You scored $score out of $totalQuestions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        val percent = ((score.toFloat() / totalQuestions) * 100).toInt()
                        Surface(
                            color = if (percent >= 70) Color(0xFF10B981).copy(alpha = 0.15f) else Color(0xFFF59E0B).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = when {
                                    percent >= 90 -> "🌟 LPU Sustainability Master ($percent%)"
                                    percent >= 70 -> "🌿 Campus Eco Champion ($percent%)"
                                    else -> "🌱 Green Apprentice ($percent%)"
                                },
                                fontWeight = FontWeight.Bold,
                                color = if (percent >= 70) Color(0xFF047857) else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        if (!pointsAwarded) {
                            LaunchedEffect(Unit) {
                                pointsAwarded = true
                                sessionManager.addEcoPoints(50)
                                Toast.makeText(context, "🎉 +50 Bonus Eco-Points added to your profile!", Toast.LENGTH_LONG).show()
                            }
                        }

                        Text(
                            text = "+50 Eco Points awarded to your university leaderboard account!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Button(
                            onClick = onNavigateToLeaderboard,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.Leaderboard, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("View Campus Leaderboard", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                currentQuestionIndex = 0
                                selectedOptionIndex = null
                                isSubmitted = false
                                score = 0
                                isQuizCompleted = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Retake Quiz", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
