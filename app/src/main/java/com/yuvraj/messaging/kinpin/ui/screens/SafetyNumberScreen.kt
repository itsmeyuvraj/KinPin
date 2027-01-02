package com.yuvraj.messaging.kinpin.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvraj.messaging.kinpin.domain.pin.PinGenerator
import com.yuvraj.messaging.kinpin.domain.qr.QrCodeGenerator
import com.yuvraj.messaging.kinpin.ui.theme.KinPinOnlineGreen
import com.yuvraj.messaging.kinpin.ui.theme.PinMonoStyle

@Composable
fun SafetyNumberScreen(
    peerName: String,
    peerPin: String,
    safetyNumber: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var verified by remember { mutableStateOf(false) }
    val qrBitmap = remember(safetyNumber) {
        QrCodeGenerator.generate(
            content = "kinpin-safety:${safetyNumber.replace("\n", "").replace(" ", "")}",
            sizePx = 420
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Security code", style = MaterialTheme.typography.titleLarge)
        }

        Spacer(Modifier.height(14.dp))

        Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = if (verified) KinPinOnlineGreen else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = peerName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = PinGenerator.format(peerPin),
            style = PinMonoStyle.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(18.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 0.dp,
            modifier = Modifier
                .size(204.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
        ) {
            Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = "Security code QR",
                modifier = Modifier.padding(12.dp)
            )
        }

        Spacer(Modifier.height(20.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (verified) KinPinOnlineGreen else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(20.dp)
                )
        ) {
            Text(
                text = safetyNumber,
                style = PinMonoStyle.copy(fontSize = 16.sp, lineHeight = 28.sp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(20.dp)
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Compare this code with $peerName in person or scan their QR code to confirm your chat is private.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { verified = !verified },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(if (verified) "Verified ✓" else "Mark as Verified")
        }
    }
}
