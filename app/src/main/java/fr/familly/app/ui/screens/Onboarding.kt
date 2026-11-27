package fr.familly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import fr.familly.app.data.SessionRepository
import fr.familly.app.ui.components.friendlyError
import kotlinx.coroutines.launch

@Composable
fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun SignInScreen(sessionRepo: SessionRepository) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🏡", style = MaterialTheme.typography.displayLarge)
        Text("Familly", style = MaterialTheme.typography.displaySmall)
        Text(
            "L'agenda, les repas, les courses et les anniversaires de toute la famille, au même endroit.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        sessionRepo.signInWithGoogle(ctx)
                    } catch (_: GetCredentialCancellationException) {
                    } catch (_: NoCredentialException) {
                        error = "Aucun compte Google sur ce téléphone. Ajoute-en un dans les réglages Android."
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Connexion…" else "Se connecter avec Google") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center) }
    }
}

@Composable
fun FamilySetupScreen(sessionRepo: SessionRepository, suggestedName: String) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf<String?>(null) }
    var myName by remember { mutableStateOf(suggestedName.substringBefore(' ')) }
    var familyName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (e: Exception) { error = friendlyError(e) }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Bienvenue !", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            myName, { myName = it }, label = { Text("Ton prénom (visible par la famille)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        when (mode) {
            null -> {
                Text("Première personne de la famille à installer l'appli ? Crée la famille. Sinon, demande un code à un parent.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { mode = "create" }, modifier = Modifier.fillMaxWidth()) { Text("Créer notre famille") }
                OutlinedButton(onClick = { mode = "join" }, modifier = Modifier.fillMaxWidth()) { Text("J'ai un code d'invitation") }
            }
            "create" -> {
                OutlinedTextField(
                    familyName, { familyName = it }, label = { Text("Nom de la famille (ex. : Famille Martin)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Text("Tu seras parent (administrateur). Tu pourras ensuite inviter les autres depuis Plus > Famille.",
                    style = MaterialTheme.typography.bodySmall)
                Button(
                    enabled = !busy && myName.isNotBlank() && familyName.isNotBlank(),
                    onClick = { run { sessionRepo.createFamily(familyName.trim(), myName.trim()) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Création…" else "Créer") }
                TextButton(onClick = { mode = null }) { Text("Retour") }
            }
            "join" -> {
                OutlinedTextField(
                    code, { code = it.uppercase().take(6) }, label = { Text("Code à 6 caractères") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                )
                Button(
                    enabled = !busy && myName.isNotBlank() && code.length == 6,
                    onClick = { run { sessionRepo.joinFamily(code, myName.trim()) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Connexion…" else "Rejoindre") }
                TextButton(onClick = { mode = null }) { Text("Retour") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { sessionRepo.signOut() }) { Text("Changer de compte Google") }
    }
}
