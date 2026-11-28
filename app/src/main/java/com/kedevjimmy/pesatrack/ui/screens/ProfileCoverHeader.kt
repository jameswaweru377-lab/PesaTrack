package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

import androidx.compose.material3.MaterialTheme
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.profile.ProfileCoverStore
import com.kedevjimmy.pesatrack.data.profile.ProfilePhotoStore
import com.kedevjimmy.pesatrack.ui.theme.ProfileVisualColors as C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileDetailTopBar(back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) {
            Icon(Icons.Rounded.ChevronLeft, "Back to More", tint = MaterialTheme.colorScheme.onBackground)
        }
        Text("Profile", style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
internal fun ProfileCoverHeader(
    name: String,
    avatar: String,
    onBack: () -> Unit,
    onAvatarEdit: () -> Unit
) {
    val context = LocalContext.current
    val coverStore = remember(context) { ProfileCoverStore(context) }
    val photoStore = remember(context) { ProfilePhotoStore(context) }
    val avatarPhoto = remember(context) { photoStore.load() }
    var coverPhoto by remember(context) { mutableStateOf(coverStore.load()) }
    var busy by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val success = withContext(Dispatchers.IO) {
                val decoded = photoStore.decodeSelected(uri)
                try { decoded != null && coverStore.save(decoded) }
                finally { decoded?.recycle() }
            }
            if (success) coverPhoto = withContext(Dispatchers.IO) { coverStore.load() }
            busy = false
            snackbar.showSnackbar(if (success) "Cover photo updated" else "Couldn't save this image. Try another photo under 12 MB.")
        }
    }
    val chooseCover = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        ProfileCoverArtwork(
            cover = coverPhoto, busy = busy, onBack = onBack,
            onPersonal = onAvatarEdit,
            onAvatar = onAvatarEdit,
            onEditCover = chooseCover,
            onResetCover = {
                scope.launch {
                    val success = withContext(Dispatchers.IO) { coverStore.clear() }
                    if (success) coverPhoto = null
                    snackbar.showSnackbar(
                        if (success) "Default cover restored" else "Couldn't remove the cover"
                    )
                }
            }
        )
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(168.dp)) {
                Column(
                    Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Pesa\nTrack", color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Cursive,
                        fontSize = 26.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
                    Box(Modifier.padding(top = 4.dp).width(42.dp).height(2.dp)
                        .background(C.leaf, CircleShape))
                }
                ProfileAvatarArtwork(name, avatar, avatarPhoto, onAvatarEdit,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 68.dp))
            }
            ProfileIdentityDetails(name)
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ProfileCoverArtwork(
    cover: Bitmap?, busy: Boolean, onBack: () -> Unit,
    onPersonal: () -> Unit, onAvatar: () -> Unit,
    onEditCover: () -> Unit, onResetCover: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(264.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (cover == null) {
            Image(painterResource(R.drawable.profile_default_nairobi_cover),
                "Default Nairobi cover photo", Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
        } else {
            Image(cover.asImageBitmap(), "Your cover photo", Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent,
            .28f to Color.Transparent,
            .49f to MaterialTheme.colorScheme.background.copy(alpha = .36f),
            .72f to MaterialTheme.colorScheme.background.copy(alpha = .90f),
            .95f to MaterialTheme.colorScheme.background,
            1f to MaterialTheme.colorScheme.background
        )))
        IconButton(onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(48.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = .32f))) {
            Icon(Icons.Rounded.ChevronLeft, "Back", Modifier.size(32.dp), tint = Color.White)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            IconButton(onClick = { menuOpen = true }, enabled = !busy,
                modifier = Modifier.size(48.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .32f))) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp),
                    color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.MoreHoriz, "Profile options",
                    Modifier.size(24.dp), tint = Color.White)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Personal information") },
                    onClick = { menuOpen = false; onPersonal() }
                )
                DropdownMenuItem(
                    text = { Text("Edit profile photo") },
                    onClick = { menuOpen = false; onAvatar() }
                )
                DropdownMenuItem(
                    text = { Text("Change background image") },
                    onClick = { menuOpen = false; onEditCover() }
                )
                DropdownMenuItem(
                    text = { Text("Restore default background") },
                    onClick = { menuOpen = false; onResetCover() }
                )
            }
        }
    }
}

@Composable
private fun ProfileAvatarArtwork(
    name: String, avatar: String, avatarPhoto: Bitmap?, onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.size(96.dp).clip(CircleShape)
        .clickable(onClick = onEdit, role = Role.Button)
        .semantics { contentDescription = "Change profile photo"; role = Role.Button }) {
        val avatarBackground = if (MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas)
            MaterialTheme.colorScheme.surfaceVariant else C.cream
        Surface(Modifier.fillMaxSize(), shape = CircleShape,
            color = avatarBackground, border = BorderStroke(4.dp, avatarBackground)) {
            Box(contentAlignment = Alignment.Center) {
                if (avatarPhoto != null) Image(avatarPhoto.asImageBitmap(), "Profile photo",
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text(profileAvatarLabel(name, avatar), color = MaterialTheme.colorScheme.primary,
                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
                    fontSize = 32.sp)
            }
        }
    }
}

@Composable
internal fun ProfileIdentityDetails(name: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name.ifBlank { "Your profile" }, modifier = Modifier.widthIn(max = 248.dp),
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onBackground, fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.VerifiedUser, "Profile stored on device",
                modifier = Modifier.size(18.dp), tint = C.leaf)
        }
        Text("PERSONAL • PRIVATE • ON DEVICE", color = MaterialTheme.colorScheme.primary,
            fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Your money, your plans", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        Box(Modifier.width(40.dp).height(2.dp).background(C.leaf, CircleShape))
    }
}
