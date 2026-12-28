package com.company.noir.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun AuthScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onAuthenticated: () -> Unit
) {
    val isBusy by viewModel.isAuthBusy.collectAsState()
    val error by viewModel.authError.collectAsState()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current

    var mode by remember { mutableStateOf("login") } // login, register, reset
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }

        Text("NOIR Account", style = MaterialTheme.typography.displaySmall)
        Text(
            "Sign in to sync your watch history, library, extensions, and audio offsets across devices.",
            style = MaterialTheme.typography.bodyMedium
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == "login", onClick = { mode = "login" }, label = { Text("Sign In") })
            FilterChip(selected = mode == "register", onClick = { mode = "register" }, label = { Text("Create") })
            FilterChip(selected = mode == "reset", onClick = { mode = "reset" }, label = { Text("Reset") })
        }

        error?.let { NoirErrorBanner(message = it) }

        if (mode == "register") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (mode != "reset") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = {
                when (mode) {
                    "login" -> viewModel.signInEmail(email, password, onAuthenticated)
                    "register" -> viewModel.registerEmail(name, email, password, onAuthenticated)
                    "reset" -> viewModel.sendPasswordReset(email)
                }
            },
            enabled = !isBusy && email.isNotBlank() && (mode == "reset" || password.length >= 6),
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
            } else {
                Text(
                    when (mode) {
                        "register" -> "Create Account"
                        "reset" -> "Send Reset Email"
                        else -> "Sign In"
                    }
                )
            }
        }

        OutlinedButton(
            onClick = { viewModel.signInGoogle(context, onAuthenticated) },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, NoirColors.Border),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Continue with Google", color = Color.White)
        }

        TextButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Continue as Guest", color = NoirColors.TextSecondary)
        }
    }
}
