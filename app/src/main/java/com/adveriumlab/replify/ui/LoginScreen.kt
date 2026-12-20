package com.adveriumlab.replify.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.ApiException
import com.adveriumlab.replify.data.Store
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(api: Api, store: Store, onDone: () -> Unit) {
    var server by remember { mutableStateOf(store.server) }
    var email by remember { mutableStateOf(store.userEmail ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showServer by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(40.dp))
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(P.blue), contentAlignment = Alignment.Center) {
            Text("R", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text("Replify", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = P.text)
        Text("Sign in with the account your admin made for you.", color = P.sub, fontSize = 15.sp)
        Spacer(Modifier.height(24.dp))
        Field(email, { email = it }, "Email", keyboard = KeyboardType.Email)
        Spacer(Modifier.height(12.dp))
        Field(password, { password = it }, "Password", password = true)
        if (showServer) {
            Spacer(Modifier.height(12.dp))
            Field(server, { server = it }, "Server address", keyboard = KeyboardType.Uri)
        }
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error ?: "", color = P.red, fontSize = 14.5.sp)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = "Sign in",
            modifier = Modifier.fillMaxWidth(),
            enabled = email.isNotBlank() && password.isNotBlank(),
            busy = busy,
            onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        val address = server.trim().let { if (it.startsWith("http")) it else "https://$it" }
                        api.login(address, email, password, "${Build.MANUFACTURER} ${Build.MODEL}")
                        onDone()
                    } catch (e: ApiException) {
                        error = e.message
                    } catch (e: Exception) {
                        error = "Something went wrong: ${e.message}"
                    } finally {
                        busy = false
                    }
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            if (showServer) "Hide server address" else "Server: ${server.removePrefix("https://")}",
            Modifier.clickable { showServer = !showServer }.padding(vertical = 8.dp),
            color = P.blue, fontSize = 14.sp,
        )
    }
}
