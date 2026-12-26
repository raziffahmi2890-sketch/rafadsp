package com.rafaaudio.rafadsp.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun CreditsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val whatsappUrl = "https://wa.me/6287812412047"

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Tentang RQpro", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                
                Text(
                    text = "Aplikasi ini dibuat oleh Rafa Audio. RQpro dirancang khusus untuk kebutuhan musik pengiring karaoke live TikTok dengan pemrosesan audio DSP profesional.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8A94A6)
                )

                HorizontalDivider(color = Color(0xFF1E2330))

                Text("Kontak Pengembang:", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl))
                            context.startActivity(intent)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Ikon WhatsApp sederhana (bisa diganti dengan ikon vektor)
                    Text("WhatsApp: 0878-1241-2047", color = Color(0xFF00E5FF), fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E2330))
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}
