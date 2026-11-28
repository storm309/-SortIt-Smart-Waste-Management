package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.sortit.app.data.AuthRepository
import com.sortit.app.data.local.SessionManager
import com.sortit.app.model.UserRole
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary
import kotlinx.coroutines.launch

/**
 * Modern Responsive Registration Screen with Real-Time Firebase Auth & Firestore Sync
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    navController: NavHostController? = null,
    onRegisterSuccess: () -> Unit = {},
    onNavigateToLogin: () -> Unit = { navController?.popBackStack() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager.getInstance(context) }
    val authRepo = remember { AuthRepository() }

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var campusId by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf(UserRole.STUDENT) }
    var isLoading by remember { mutableStateOf(false) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var campusIdError by remember { mutableStateOf<String?>(null) }
    var departmentError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    fun validateRegisterForm(): Boolean {
        var valid = true
        if (name.trim().length < 2) {
            nameError = "Please enter your full name (at least 2 characters)"
            valid = false
        } else {
            nameError = null
        }

        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            emailError = "Email address cannot be empty"
            valid = false
        } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            emailError = "Please enter a valid email (e.g. user@campus.edu)"
            valid = false
        } else {
            emailError = null
        }

        if (campusId.trim().length < 2) {
            campusIdError = if (selectedRole == UserRole.STUDENT) "Please enter valid Student Roll No." else "Please enter valid Staff / Admin ID"
            valid = false
        } else {
            campusIdError = null
        }

        if (department.trim().length < 2) {
            departmentError = "Please specify department or academic block"
            valid = false
        } else {
            departmentError = null
        }

        if (password.length < 6) {
            passwordError = "Password must be at least 6 characters"
            valid = false
        } else {
            passwordError = null
        }

        return valid
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Create SortIt Account",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = SortItPrimary
            )
            Text(
                text = "Real-time registration for LPU campus waste management",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Role Choice Cards (Responsive Row)
            Text(
                text = "Select Account Role:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UserRole.entries.forEach { role ->
                    val isSelected = selectedRole == role
                    Surface(
                        onClick = { selectedRole = role },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) SortItPrimary else MaterialTheme.colorScheme.surface,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when (role) {
                                    UserRole.STUDENT -> "🎓 Student"
                                    UserRole.WORKER -> "👷 Worker"
                                    UserRole.ADMIN -> "🛡️ Admin"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Responsive Form Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            if (nameError != null) nameError = null
                        },
                        label = { Text("Your Full Name") },
                        placeholder = { Text("e.g. Anurag Yadav") },
                        leadingIcon = { Icon(Icons.Default.Person, null, tint = if (nameError != null) MaterialTheme.colorScheme.error else SortItPrimary) },
                        isError = nameError != null,
                        supportingText = {
                            if (nameError != null) {
                                Text(nameError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            if (emailError != null) emailError = null
                        },
                        label = { Text("Campus / Personal Email") },
                        placeholder = { Text("e.g. yourname@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.Email, null, tint = if (emailError != null) MaterialTheme.colorScheme.error else SortItPrimary) },
                        isError = emailError != null,
                        supportingText = {
                            if (emailError != null) {
                                Text(emailError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = campusId,
                        onValueChange = {
                            campusId = it
                            if (campusIdError != null) campusIdError = null
                        },
                        label = { Text(if (selectedRole == UserRole.STUDENT) "Student Roll No / Registration ID" else "Staff / Admin ID") },
                        placeholder = { Text("e.g. 12204567") },
                        leadingIcon = { Icon(Icons.Default.Badge, null, tint = if (campusIdError != null) MaterialTheme.colorScheme.error else SortItPrimary) },
                        isError = campusIdError != null,
                        supportingText = {
                            if (campusIdError != null) {
                                Text(campusIdError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = department,
                        onValueChange = {
                            department = it
                            if (departmentError != null) departmentError = null
                        },
                        label = { Text("Department / Academic Block") },
                        placeholder = { Text("e.g. School of CSE, Block 34") },
                        leadingIcon = { Icon(Icons.Default.Business, null, tint = if (departmentError != null) MaterialTheme.colorScheme.error else SortItPrimary) },
                        isError = departmentError != null,
                        supportingText = {
                            if (departmentError != null) {
                                Text(departmentError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            if (passwordError != null) passwordError = null
                        },
                        label = { Text("Password (minimum 6 chars)") },
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = if (passwordError != null) MaterialTheme.colorScheme.error else SortItPrimary) },
                        isError = passwordError != null,
                        supportingText = {
                            if (passwordError != null) {
                                Text(passwordError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            if (!validateRegisterForm()) {
                                Toast.makeText(context, "Please complete all required fields properly", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            isLoading = true
                            scope.launch {
                                val result = authRepo.registerWithEmail(
                                    name = name.trim(),
                                    email = email.trim(),
                                    password = password,
                                    role = selectedRole,
                                    campusId = campusId.trim(),
                                    department = department.trim()
                                )
                                isLoading = false
                                result.fold(
                                    onSuccess = { session ->
                                        sessionManager.setSession(session)
                                        Toast.makeText(context, "Welcome, ${session.name}! Registered as ${session.role.displayName}.", Toast.LENGTH_LONG).show()
                                        onRegisterSuccess()
                                    },
                                    onFailure = { err ->
                                        val errorMsg = err.message ?: "Registration failed: An account with this email already exists."
                                        emailError = errorMsg
                                        Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Registering...")
                        } else {
                            Text("Register Account", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            TextButton(onClick = onNavigateToLogin) {
                Text("Already registered? Back to Login", color = SortItPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}