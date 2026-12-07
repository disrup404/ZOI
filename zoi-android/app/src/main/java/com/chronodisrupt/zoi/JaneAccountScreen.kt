package com.chronodisrupt.zoi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseUser

@Composable
fun JaneAccountScreen(
    user: FirebaseUser,
    onBack: () -> Unit,
    onAccountChanged: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    var registerMode by remember { mutableStateOf(user.isAnonymous) }
    var displayName by remember { mutableStateOf(user.displayName.orEmpty()) }
    var email by remember { mutableStateOf(user.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val accountFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color(0xFFF4F7FB),
        unfocusedTextColor = Color(0xFFF4F7FB),
        focusedContainerColor = Color(0xFF111C2A),
        unfocusedContainerColor = Color(0xFF111C2A),
        focusedBorderColor = Color(0xFF55B9FF),
        unfocusedBorderColor = Color(0xFF35485F),
        focusedLabelColor = Color(0xFF75C9FF),
        unfocusedLabelColor = Color(0xFF9BAABD),
        cursorColor = Color(0xFF75C9FF)
    )
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var feedbackIsError by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val credentialManager = remember { CredentialManager.create(context) }
    val coroutineScope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf("") }

    if (!user.isAnonymous && !user.isEmailVerified) {
        EmailVerificationGate(
            user = user,
            onVerified = onAccountChanged,
            onSwitchAccount = {
                JaneFirebase.signOutToGuest { _, error ->
                    if (error == null) onAccountChanged()
                }
            }
        )
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080D18)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TextButton(onClick = onBack) { Text("‹  BACK", color = Color(0xFF75C9FF)) }
            Text("Your Jane account", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(
                if (user.isAnonymous) "You're currently using Jane as a guest. Create an account to keep your conversations when you change devices."
                else "Your account is connected to Jane's cloud history.",
                color = Color(0xFF9BAABD), fontSize = 13.sp, lineHeight = 20.sp
            )

            if (!user.isAnonymous) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF142337),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(user.displayName?.takeIf { it.isNotBlank() } ?: "Jane user", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(user.email ?: "Email unavailable", color = Color(0xFF9BAABD), fontSize = 13.sp)
                        Text(
                            if (user.isEmailVerified) "Email verified" else "Email not verified",
                            color = if (user.isEmailVerified) Color(0xFF79D6A3) else Color(0xFFFFC080),
                            fontSize = 11.sp
                        )
                        if (!user.isEmailVerified) {
                            Text(
                                "Verify your email so you can confirm ownership of this account.",
                                color = Color(0xFF9BAABD),
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                            TextButton(
                                onClick = {
                                    busy = true
                                    JaneFirebase.sendEmailVerification { error ->
                                        busy = false
                                        feedback = if (error == null) {
                                            "Verification email sent. Check your inbox and spam folder."
                                        } else {
                                            error.localizedMessage ?: "Couldn't send the verification email."
                                        }
                                        feedbackIsError = error != null
                                    }
                                },
                                enabled = !busy
                            ) { Text("RESEND VERIFICATION EMAIL", color = Color(0xFF75C9FF)) }
                            TextButton(
                                onClick = {
                                    busy = true
                                    user.reload().addOnCompleteListener { task ->
                                        busy = false
                                        feedback = if (task.isSuccessful && user.isEmailVerified) {
                                            "Email verified."
                                        } else if (task.isSuccessful) {
                                            "Firebase still reports this email as unverified. Open the link in your email, then check again."
                                        } else {
                                            task.exception?.localizedMessage ?: "Couldn't refresh account status."
                                        }
                                        feedbackIsError = !task.isSuccessful
                                    }
                                },
                                enabled = !busy
                            ) { Text("I'VE VERIFIED, CHECK AGAIN", color = Color(0xFF9BAABD)) }
                        }
                    }
                }
                Button(
                    onClick = {
                        busy = true
                        JaneFirebase.signOutToGuest { _, error ->
                            busy = false
                            if (error != null) {
                                feedback = error.localizedMessage ?: "Couldn't switch to guest mode."
                                feedbackIsError = true
                            } else {
                                feedback = "Switched to a new guest session. Your registered account's cloud history remains saved."
                                feedbackIsError = false
                                onAccountChanged()
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF26384D))
                ) { Text(if (busy) "PLEASE WAIT…" else "SIGN OUT") }
                Button(
                    onClick = {
                        deletePassword = ""
                        deleteError = ""
                        showDeleteDialog = true
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D3440))
                ) { Text("DELETE ACCOUNT") }
            } else {
                Button(
                    onClick = {
                        busy = true
                        feedback = ""
                        feedbackIsError = false
                        coroutineScope.launch {
                            try {
                                val googleOption = GetGoogleIdOption.Builder()
                                    .setServerClientId(context.getString(R.string.default_web_client_id))
                                    .setFilterByAuthorizedAccounts(false)
                                    .setAutoSelectEnabled(false)
                                    .build()
                                val request = GetCredentialRequest.Builder()
                                    .addCredentialOption(googleOption)
                                    .build()
                                val result = credentialManager.getCredential(context, request)
                                val credential = result.credential
                                if (credential !is CustomCredential ||
                                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                ) {
                                    throw IllegalStateException("Google didn't return a supported sign-in credential.")
                                }
                                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                                JaneFirebase.signInWithGoogle(googleCredential.idToken) { _, error ->
                                    busy = false
                                    if (error != null) {
                                        feedback = error.localizedMessage ?: "Google sign-in failed. Try again."
                                        feedbackIsError = true
                                    } else {
                                        feedback = "Signed in with Google."
                                        feedbackIsError = false
                                        onAccountChanged()
                                    }
                                }
                            } catch (error: Exception) {
                                busy = false
                                feedback = error.localizedMessage ?: "Google sign-in was cancelled or couldn't start."
                                feedbackIsError = true
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF2F5F8))
                ) {
                    Text("CONTINUE WITH GOOGLE", color = Color(0xFF172335), fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { registerMode = true; feedback = "" }) {
                        Text("CREATE ACCOUNT", color = if (registerMode) Color(0xFF75C9FF) else Color(0xFF8294AA))
                    }
                    TextButton(onClick = { registerMode = false; feedback = "" }) {
                        Text("SIGN IN", color = if (!registerMode) Color(0xFF75C9FF) else Color(0xFF8294AA))
                    }
                }
                if (!registerMode) {
                    Text(
                        "Signing into an existing account switches away from this guest profile. Its conversations stay saved locally on this device and are not merged into the other account.",
                        color = Color(0xFF8294AA), fontSize = 11.sp, lineHeight = 16.sp
                    )
                }
                if (registerMode) {
                    OutlinedTextField(
                        value = displayName, onValueChange = { displayName = it },
                        label = { Text("Name (optional)") }, singleLine = true,
                        colors = accountFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("Email address") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = accountFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = accountFieldColors,
                    trailingIcon = {
                        PasswordVisibilityToggle(visible = showPassword) {
                            showPassword = !showPassword
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val cleanEmail = email.trim()
                        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
                            feedback = "Enter a valid email address."
                            feedbackIsError = true
                        } else if (password.length < 6) {
                            feedback = "Your password must contain at least 6 characters."
                            feedbackIsError = true
                        } else {
                            busy = true
                            feedback = ""
                            val complete: (com.google.firebase.auth.FirebaseUser?, Exception?) -> Unit = { updatedUser, error ->
                                busy = false
                                if (error != null) {
                                    feedback = error.localizedMessage ?: "Authentication failed."
                                    feedbackIsError = true
                                } else if (updatedUser != null) {
                                    feedback = if (registerMode) "Account created. Your guest account and its conversations have been retained." else "Signed in successfully."
                                    feedbackIsError = false
                                    onAccountChanged()
                                }
                            }
                            if (registerMode) JaneFirebase.registerOrLink(displayName, cleanEmail, password, complete)
                            else JaneFirebase.signIn(cleanEmail, password, complete)
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168BFF))
                ) {
                    Text(if (busy) "PLEASE WAIT…" else if (registerMode) "CREATE ACCOUNT" else "SIGN IN", fontWeight = FontWeight.Bold)
                }
                if (!registerMode) {
                    TextButton(
                        onClick = {
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
                                feedback = "Enter your email address first."
                                feedbackIsError = true
                            } else {
                                busy = true
                                JaneFirebase.sendPasswordReset(email) { error ->
                                    busy = false
                                    feedback = if (error == null) "Password reset email sent. Check your inbox." else error.localizedMessage ?: "Couldn't send the reset email."
                                    feedbackIsError = error != null
                                }
                            }
                        },
                        enabled = !busy
                    ) { Text("Forgot password?", color = Color(0xFF75C9FF)) }
                }
            }

            if (feedback.isNotBlank()) {
                Text(feedback, color = if (feedbackIsError) Color(0xFFFF9292) else Color(0xFF75C9FF), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            if (showDeleteDialog) {
                AlertDialog(
                    onDismissRequest = {
                        if (!busy) {
                            showDeleteDialog = false
                            deletePassword = ""
                        }
                    },
                    title = { Text("Delete your Jane account?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "This permanently deletes your cloud conversations and account profile, then removes this account. You will be switched to a new guest session. This cannot be undone.",
                                color = Color(0xFF9BAABD),
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = deletePassword,
                                onValueChange = { deletePassword = it },
                                label = { Text("Confirm your password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = accountFieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (deleteError.isNotBlank()) {
                                Text(deleteError, color = Color(0xFFFF9292), fontSize = 12.sp)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !busy && deletePassword.isNotBlank(),
                            onClick = {
                                busy = true
                                deleteError = ""
                                JaneFirebase.deleteAccount(deletePassword) { deleted, error ->
                                    busy = false
                                    if (deleted) {
                                        showDeleteDialog = false
                                        onAccountDeleted()
                                    } else {
                                        deleteError = error?.localizedMessage
                                            ?: "Jane couldn't delete this account. Try again."
                                    }
                                }
                            }
                        ) { Text(if (busy) "DELETING…" else "DELETE PERMANENTLY", color = Color(0xFFFF9292)) }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                showDeleteDialog = false
                                deletePassword = ""
                            }
                        ) { Text("CANCEL", color = Color(0xFF75C9FF)) }
                    },
                    containerColor = Color(0xFF142337),
                    titleContentColor = Color.White,
                    textContentColor = Color(0xFF9BAABD)
                )
            }
                    },
                    title = { Text("Delete guest data?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "This permanently deletes this guest account, its cloud conversations and profile, then clears its local conversation history. Jane will start a fresh guest session. This cannot be undone.",
                                color = Color(0xFF9BAABD),
                                fontSize = 13.sp
                            )
                            if (guestDeleteError.isNotBlank()) {
                                Text(guestDeleteError, color = Color(0xFFFF9292), fontSize = 12.sp)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                guestDeleteError = ""
                                JaneFirebase.deleteGuestAccount { deleted, error ->
                                    busy = false
                                    if (deleted) {
                                        showDeleteGuestDialog = false
                                        onAccountDeleted()
                                    } else {
                                        guestDeleteError = error?.localizedMessage
                                            ?: "Jane couldn't delete this guest data. Try again."
                                    }
                                }
                            }
                        ) { Text(if (busy) "DELETING…" else "DELETE GUEST DATA", color = Color(0xFFFF9292)) }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                showDeleteGuestDialog = false
                                guestDeleteError = ""
                            }
                        ) { Text("CANCEL", color = Color(0xFF75C9FF)) }
                    },
                    containerColor = Color(0xFF142337),
                    titleContentColor = Color.White,
                    textContentColor = Color(0xFF9BAABD)
                )
            }
        }
    }
}

@Composable
private fun PasswordVisibilityToggle(visible: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = if (visible) "Hide password" else "Show password"
        }
    ) {
        Canvas(Modifier.size(24.dp).padding(2.dp)) {
            val eye = Path().apply {
                moveTo(size.width * 0.06f, size.height * 0.5f)
                quadraticTo(size.width * 0.5f, size.height * 0.02f, size.width * 0.94f, size.height * 0.5f)
                quadraticTo(size.width * 0.5f, size.height * 0.98f, size.width * 0.06f, size.height * 0.5f)
                close()
            }
            val tint = Color(0xFF75C9FF)
            drawPath(eye, tint, style = Stroke(width = 1.7.dp.toPx()))
            drawCircle(tint, radius = size.minDimension * 0.13f, center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.5f))
            if (!visible) {
                drawLine(
                    tint,
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.88f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.88f, size.height * 0.12f),
                    strokeWidth = 1.8.dp.toPx()
                )
            }
        }
    }
}


@Composable
private fun EmailVerificationGate(
    user: FirebaseUser,
    onVerified: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("A verification link was sent to your email address.") }
    var isError by remember { mutableStateOf(false) }

    val fieldColor = Color(0xFF9BAABD)
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080D18)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 26.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("VERIFY YOUR EMAIL", color = Color(0xFF75C9FF), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            Text("One last thing.", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Jane needs you to verify your email before you can continue. Open the link sent to:",
                color = fieldColor, fontSize = 14.sp, lineHeight = 21.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(user.email.orEmpty(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(18.dp))
            Text(
                message,
                color = if (isError) Color(0xFFFF9292) else Color(0xFF75C9FF),
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = {
                    busy = true
                    message = ""
                    user.reload().addOnCompleteListener { task ->
                        busy = false
                        val refreshed = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                        if (task.isSuccessful && refreshed?.isEmailVerified == true) {
                            message = "Email verified. Opening Jane…"
                            onVerified()
                        } else {
                            message = if (task.isSuccessful) {
                                "Not verified yet. Open the link in your inbox, then check again."
                            } else {
                                task.exception?.localizedMessage ?: "Couldn't refresh your account. Try again."
                            }
                            isError = !task.isSuccessful
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168BFF))
            ) { Text(if (busy) "CHECKING…" else "I'VE VERIFIED MY EMAIL", fontWeight = FontWeight.Bold) }
            TextButton(
                onClick = {
                    busy = true
                    JaneFirebase.sendEmailVerification { error ->
                        busy = false
                        message = if (error == null) "A new verification link has been sent. Check your inbox and spam folder."
                        else error.localizedMessage ?: "Couldn't resend the verification email."
                        isError = error != null
                    }
                },
                enabled = !busy
            ) { Text("RESEND VERIFICATION EMAIL", color = Color(0xFF75C9FF)) }
            TextButton(onClick = onSwitchAccount, enabled = !busy) {
                Text("USE A DIFFERENT ACCOUNT", color = Color(0xFF9BAABD))
            }
        }
    }
}
