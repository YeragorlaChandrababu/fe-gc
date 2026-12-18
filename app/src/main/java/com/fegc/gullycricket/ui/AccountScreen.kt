package com.fegc.gullycricket.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(viewModel: AccountViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(state.error, snackbarHostState, viewModel::clearError)
    ShowAppSnackbar(state.notice, snackbarHostState, viewModel::clearNotice)
    val context = LocalContext.current
    val activity = context.findActivity()
    val credentialManager = remember(activity, context) {
        CredentialManager.create(activity ?: context)
    }
    val coroutineScope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var creatingAccount by remember { mutableStateOf(false) }
    var registrationName by remember { mutableStateOf("") }
    var googlePickerBusy by remember { mutableStateOf(false) }
    var showGoogleHelp by remember { mutableStateOf(false) }
    val authBusy = state.isBusy || googlePickerBusy
    var displayName by remember(state.account?.id) { mutableStateOf("") }
    var showSignOut by remember { mutableStateOf(false) }
    val preferredName = state.profile?.displayName?.takeIf { it.isNotBlank() }
        ?: state.account?.displayName?.takeIf { it.isNotBlank() }
    LaunchedEffect(state.account?.id, preferredName) {
        displayName = preferredName.orEmpty()
        password = ""
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Account") },
                navigationIcon = { BackIconButton(onBack) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CricketHero(
                "YOUR ACCOUNT",
                preferredName ?: if (state.account != null) "Complete your profile" else "Join your cricket community",
                if (state.account != null) "Manage your profile, match backup and account access." else "Sign in to share match scores and back up your matches. Local scoring works without signing in."
            ) { }
            com.fegc.gullycricket.ui.theme.AppearanceSettings()
            if (state.account == null) GuestBackupNote()
            if (state.account != null) {
                state.account?.email?.let { CricketFactRow("Email", it) }
                Text(if (state.profile == null) "Complete your cricket profile" else "Player profile",
                    style = MaterialTheme.typography.titleMedium)
                if (preferredName == null) Text("Enter your name to complete your cricket profile.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    enabled = !authBusy,
                    supportingText = { Text("This name can be used across your cricket profile.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { viewModel.saveDisplayName(displayName) },
                    enabled = !authBusy && displayName.trim().isNotBlank() &&
                        displayName.trim().length <= 60 && displayName.trim() != state.profile?.displayName,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save profile")
                }
                androidx.compose.material3.HorizontalDivider()
                Text("Backup & sync", style = MaterialTheme.typography.titleMedium)
                CricketFactRow("Backup mode", "Automatic when connected")
                Text("Matches, teams, players and leagues are saved locally first. Backup and restoration run automatically when connected.",
                    style = MaterialTheme.typography.bodySmall)
                CricketFactRow("Pending changes", state.pendingChanges?.let { if (it == 0) "None queued" else "$it awaiting sync or review" } ?: "Checking…")
                state.syncSummary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = viewModel::syncNow, enabled = !authBusy, modifier = Modifier.fillMaxWidth()) {
                    Text("Sync now")
                }
                Text("Keep the app installed until pending changes have synced.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.HorizontalDivider()
                Text("Invitations", style = MaterialTheme.typography.titleMedium)
                Text("Share an invitation code only when someone needs to invite you.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = {
                    val id = state.account?.id ?: return@OutlinedButton
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Cricket invitation code", id))
                }, modifier = Modifier.fillMaxWidth()) { Text("Copy invitation code") }
                OutlinedButton(onClick = { showSignOut = true }, enabled = !authBusy,
                    modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
            } else {
                Button(
                    onClick = {
                        if (authBusy) return@Button
                        viewModel.clearGoogleError()
                        val clientIdResource = context.resources.getIdentifier(
                            "default_web_client_id", "string", context.packageName
                        )
                        when {
                            activity == null -> viewModel.googleSignInFailed("Google sign-in needs an active screen. Reopen the app.")
                            clientIdResource == 0 -> viewModel.googleSignInFailed("Google OAuth web client is missing from this build.")
                            else -> {
                                googlePickerBusy = true
                                coroutineScope.launch {
                                    try {
                                        val clientId = context.getString(clientIdResource)
                                        require(clientId.isNotBlank()) { "Missing OAuth client" }
                                        val request = GetCredentialRequest.Builder()
                                            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                                            .build()
                                        val credential = credentialManager.getCredential(activity, request).credential
                                        if (credential is CustomCredential &&
                                            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                                            viewModel.signInWithGoogle(token)
                                        } else {
                                            viewModel.googleSignInFailed("Google did not return a supported sign-in credential.")
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: GetCredentialCancellationException) {
                                        viewModel.googleSignInFailed("Google sign-in did not complete. Retry. If the account picker closes after selection, check the APK signing fingerprints in Firebase.")
                                    } catch (_: NoCredentialException) {
                                        viewModel.googleSignInFailed("No Google credential was returned. Check your Google account and update Google Play services.")
                                    } catch (_: GetCredentialProviderConfigurationException) {
                                        viewModel.googleSignInFailed("Google credential provider is unavailable. Update Google Play services and retry.")
                                    } catch (failure: GetCredentialException) {
                                        android.util.Log.w("GoogleSignIn", "Credential request failed: " + failure.type)
                                        viewModel.googleSignInFailed("Google could not return a credential. Check the sign-in setup and retry.")
                                    } catch (failure: Exception) {
                                        android.util.Log.w("GoogleSignIn", "Credential parsing failed: " + failure.javaClass.simpleName)
                                        viewModel.googleSignInFailed("Google sign-in could not finish. Please retry.")
                                    } finally {
                                        googlePickerBusy = false
                                    }
                                }
                            }
                        }
                    },
                    enabled = !authBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (googlePickerBusy) "Choose your Google account…" else if (state.isBusy) "Signing in…" else "Continue with Google")
                }
                if (authBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.googleError?.let { message ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                        Text(message, Modifier.fillMaxWidth().padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                TextButton(onClick = { showGoogleHelp = true }, enabled = !authBusy) { Text("Google sign-in help") }
                if (creatingAccount) {
                    OutlinedTextField(value = registrationName, onValueChange = { registrationName = it },
                        label = { Text("Full name / cricket display name") }, singleLine = true,
                        enabled = !authBusy, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !authBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !authBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!creatingAccount) {
                    TextButton(
                        onClick = { viewModel.sendPasswordReset(email) },
                        enabled = !authBusy && email.trim().contains('@')
                    ) {
                        Text("Forgot password?")
                    }
                }
                if (creatingAccount) {
                    Text(
                        "Use a valid email address and a password of at least 6 characters.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Button(
                    onClick = {
                        if (creatingAccount) viewModel.register(email, password, registrationName)
                        else viewModel.signIn(email, password)
                    },
                    enabled = !authBusy &&
                        email.trim().contains('@') &&
                        (if (creatingAccount) password.length >= 6 && registrationName.trim().length in 1..60 else password.isNotBlank()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            state.isBusy -> "Please wait…"
                            creatingAccount -> "Create account"
                            else -> "Sign in"
                        }
                    )
                }
                TextButton(
                    onClick = { creatingAccount = !creatingAccount },
                    enabled = !authBusy
                ) {
                    Text(
                        if (creatingAccount) "Already have an account? Sign in"
                        else "New here? Create an account"
                    )
                }
            }

        }
    }
    if (showGoogleHelp) {
        val certificates = remember(context) { installedSigningCertificates(context) }
        var copied by remember { mutableStateOf<String?>(null) }
        fun copyFingerprint(label: String, value: String) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
            copied = "$label copied"
        }
        AlertDialog(
            onDismissRequest = { showGoogleHelp = false },
            title = { Text("Google sign-in setup") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Register these exact APK fingerprints in Firebase project settings, then refresh google-services.json. Keep the same APK signing key for future builds.")
                    CricketFactRow("Package", context.packageName)
                    if (certificates.isEmpty()) {
                        Text("No signing certificate could be read. Use the APK's apksigner verification report.")
                    }
                    certificates.forEachIndexed { index, certificate ->
                        if (certificates.size > 1) Text("Signer ${index + 1}", style = MaterialTheme.typography.titleSmall)
                        listOf("SHA-1" to certificate.sha1, "SHA-256" to certificate.sha256).forEach { (label, value) ->
                            Text("$label · ${value.split(':').size} bytes", style = MaterialTheme.typography.labelMedium)
                            SelectionContainer {
                                Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                            }
                            OutlinedButton(onClick = { copyFingerprint(label, value) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Copy $label")
                            }
                        }
                    }
                    copied?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            },
            confirmButton = { TextButton(onClick = { showGoogleHelp = false }) { Text("Close") } }
        )
    }
    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Saved data remains on this device. Account backup resumes when you sign in again.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOut = false
                    viewModel.signOut()
                    viewModel.clearGoogleError()
                    coroutineScope.launch {
                        try { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (failure: Exception) { android.util.Log.w("GoogleSignIn", "Credential state could not be cleared") }
                    }
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { showSignOut = false }) { Text("Cancel") } }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
