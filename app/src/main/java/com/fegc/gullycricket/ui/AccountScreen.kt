package com.fegc.gullycricket.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.credentials.CredentialManager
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
    val credentialManager = androidx.compose.runtime.remember(context) {
        CredentialManager.create(context)
    }
    val coroutineScope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var creatingAccount by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CricketHero(
                "YOUR ACCOUNT",
                state.profile?.displayName?.takeIf { it.isNotBlank() } ?: if (state.account != null) "Cricket profile" else "Join your cricket community",
                if (state.account != null) "Manage your profile, match backup and account access." else "Sign in to share match scores and back up your matches. Local scoring works without signing in."
            ) { }
            if (state.account != null) {
                LaunchedEffect(state.profile?.displayName) {
                    state.profile?.displayName?.let { displayName = it }
                }
                Text("Signed in as ${state.account?.email ?: "Firebase user"}")
                Text("Player profile", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    enabled = !state.isBusy,
                    supportingText = { Text("This name can be used across your cricket profile.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { viewModel.saveDisplayName(displayName) },
                    enabled = !state.isBusy && displayName.trim().isNotBlank() &&
                        displayName.trim() != state.profile?.displayName,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save profile")
                }
                Text("Your user ID", style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Text(state.account?.id.orEmpty())
                }
                Text(
                    "Share this ID with someone who wants to grant you access to a match.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = viewModel::syncMatches,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.isBusy) "Syncing…" else "Sync match data")
                }
                state.syncSummary?.let { Text(it) }
                Button(
                    onClick = viewModel::signOut,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign out")
                }
            } else {
                Button(
                    onClick = {
                        val activity = context.findActivity()
                        val clientIdResource = context.resources.getIdentifier(
                            "default_web_client_id",
                            "string",
                            context.packageName
                        )
                        when {
                            activity == null -> viewModel.showError(
                                "Google sign-in is unavailable in this screen."
                            )
                            clientIdResource == 0 -> viewModel.showError(
                                "Enable Google sign-in in Firebase and add its web OAuth client."
                            )
                            else -> {
                                val option = GetSignInWithGoogleOption.Builder(
                                    context.getString(clientIdResource)
                                ).build()
                                val request = GetCredentialRequest.Builder()
                                    .addCredentialOption(option)
                                    .build()
                                coroutineScope.launch {
                                    try {
                                        val response = credentialManager.getCredential(
                                            activity,
                                            request
                                        )
                                        val credential = response.credential
                                        if (
                                            credential !is CustomCredential ||
                                            credential.type !=
                                            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                        ) {
                                            viewModel.showError(
                                                "Google sign-in returned an unsupported credential."
                                            )
                                        } else {
                                            val googleCredential =
                                                GoogleIdTokenCredential.createFrom(credential.data)
                                            viewModel.signInWithGoogle(googleCredential.idToken)
                                        }
                                    } catch (_: GetCredentialCancellationException) {
                                    } catch (_: NoCredentialException) {
                                        viewModel.showError(
                                            "Google sign-in couldn't retrieve an account. Check " +
                                                "that Google Play services is updated and your " +
                                                "account is available to Google apps, then try " +
                                                "again or use email and password."
                                        )
                                    } catch (error: Exception) {
                                        viewModel.showError(
                                            error.message ?: "Could not start Google sign-in."
                                        )
                                    }
                                }
                            }
                        }
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Continue with Google")
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!creatingAccount) {
                    TextButton(
                        onClick = { viewModel.sendPasswordReset(email) },
                        enabled = !state.isBusy && email.trim().contains('@')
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
                        if (creatingAccount) viewModel.register(email, password)
                        else viewModel.signIn(email, password)
                    },
                    enabled = !state.isBusy &&
                        email.trim().contains('@') &&
                        (if (creatingAccount) password.length >= 6 else password.isNotBlank()),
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
                    enabled = !state.isBusy
                ) {
                    Text(
                        if (creatingAccount) "Already have an account? Sign in"
                        else "New here? Create an account"
                    )
                }
            }

        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
