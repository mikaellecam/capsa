package app.capsa.feature.discover.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun ConnectServerForm(
    uiState: CapsaServerUiState,
    onConnect: (address: String, username: String, password: String, newPassword: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var address by rememberSaveable(uiState.lastAddress) { mutableStateOf(uiState.lastAddress) }
    var username by rememberSaveable { mutableStateOf("") }
    // Not saved with the state of the screen, which can end up on the disk.
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    val hasNewPassword = !uiState.needsNewPassword || newPassword.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Your own server keeps your books and comics at home, so they don't fill up this device.",
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Sign in with your account on that server. Or open its address in a browser, choose “Connect a " +
                "device”, and scan the code with the camera of this device.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            singleLine = true,
            label = { Text("Server address") },
            placeholder = { Text("192.168.1.10") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            singleLine = true,
            label = { Text("Username") },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username },
        )
        PasswordField(
            label = "Password",
            value = password,
            onValueChange = { password = it },
            isLast = !uiState.needsNewPassword,
            type = ContentType.Password,
        )
        uiState.connectMessage?.let {
            Text(text = it, color = colors.blocked, style = MaterialTheme.typography.bodySmall)
        }
        if (uiState.needsNewPassword) {
            PasswordField(
                label = "Your new password",
                value = newPassword,
                onValueChange = { newPassword = it },
                isLast = true,
                type = ContentType.NewPassword,
            )
        }
        Button(
            onClick = { onConnect(address, username, password, newPassword.takeIf { uiState.needsNewPassword }) },
            enabled = address.isNotBlank() && username.isNotBlank() && password.isNotEmpty() && hasNewPassword &&
                !uiState.isConnecting,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (uiState.isConnecting) "Connecting…" else "Connect")
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isLast: Boolean,
    type: ContentType,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth().semantics { contentType = type },
    )
}
