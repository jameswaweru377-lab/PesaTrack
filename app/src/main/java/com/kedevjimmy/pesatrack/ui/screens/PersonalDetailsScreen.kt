package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.profile.ProfileCoverStore
import com.kedevjimmy.pesatrack.data.profile.ProfilePhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** My details: kept on this phone only. The name also helps recognise money you send yourself. */
@Composable
fun PersonalDetailsScreen(padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("pesatrack_preferences", 0) }
    var name by rememberSaveable { mutableStateOf(prefs.getString("profile_name", "").orEmpty()) }
    var avatar by rememberSaveable { mutableStateOf(prefs.getString("profile_avatar", "🌿") ?: "🌿") }
    var city by rememberSaveable { mutableStateOf(prefs.getString("profile_city", "").orEmpty()) }
    var bio by rememberSaveable { mutableStateOf(prefs.getString("profile_bio", "").orEmpty()) }
    var result by remember { mutableStateOf<ProfileSaveResult?>(null) }
    var photoSaved by remember { mutableStateOf(false) }
    ProfilePage(stringResource(R.string.me_title), padding, onBack, action = stringResource(when (result) {
        // The button answers, so the answer is on screen however far down the page is.
        null -> R.string.me_save
        ProfileSaveResult.SAVED -> R.string.me_saved
        ProfileSaveResult.INVALID_NAME -> R.string.me_no_name
        ProfileSaveResult.FAILED -> R.string.me_failed
    }), onAction = {
        result = attemptProfileSave(name, avatar, city, bio, persist = { savedName, savedAvatar, savedCity, savedBio ->
            prefs.edit().putString("profile_name", savedName).putString("profile_avatar", savedAvatar)
                .putString("profile_city", savedCity).putString("profile_bio", savedBio).commit()
        })
    }) {
        item { ProfilePhotoPicker(avatar) { photoSaved = true } }
        if (photoSaved) item { Text(stringResource(R.string.me_photo_saved), color = planGood(), fontWeight = FontWeight.Bold) }
        item {
            DetailField(R.string.me_name, name, R.string.me_name_hint, help = stringResource(R.string.me_name_help), wrong = result == ProfileSaveResult.INVALID_NAME) {
                name = it.take(60); result = null }
        }
        item { DetailField(R.string.me_city, city, R.string.me_city_hint) { city = it.take(60); result = null } }
        item { DetailField(R.string.me_about, bio, R.string.me_about_hint, help = "${bio.length}/160", lines = 3) { bio = it.take(160); result = null } }
        item {
            Text(stringResource(R.string.me_face), Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("🌿", "😊", "🧑🏾", "👩🏾").forEach { value ->
                    FilterChip(avatar == value, { avatar = value; result = null }, { Text(value) }, Modifier.heightIn(min = 48.dp))
                }
            }
        }
        item { CoverChoice() }
        item { ProfileHint(stringResource(R.string.me_private)) }
    }
}

@Composable
private fun DetailField(label: Int, value: String, hint: Int, help: String? = null, wrong: Boolean = false, lines: Int = 1, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, placeholder = { Text(stringResource(hint)) },
        supportingText = help?.let { { Text(it) } }, isError = wrong, singleLine = lines == 1, maxLines = lines, shape = MaterialTheme.shapes.medium)

/** The person's own picture behind the top of Profile, as before. */
@Composable
private fun CoverChoice() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { ProfileCoverStore(context) }
    var chosen by remember { mutableStateOf(store.load() != null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val saved = withContext(Dispatchers.IO) {
                val picture = ProfilePhotoStore(context).decodeSelected(uri)
                try { picture != null && store.save(picture) } finally { picture?.recycle() }
            }
            if (saved) chosen = true
            message = if (saved) R.string.me_cover_saved else R.string.me_cover_failed
            busy = false
        }
    }
    ProfileRows(ProfileItem(Icons.Rounded.Image, stringResource(R.string.me_cover), stringResource(R.string.me_cover_line),
        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        stringResource(if (chosen) R.string.pro_change else R.string.me_add), enabled = !busy))
    if (chosen) TextButton({
        scope.launch {
            val cleared = withContext(Dispatchers.IO) { store.clear() }
            if (cleared) chosen = false
            message = if (cleared) R.string.me_cover_removed else R.string.me_cover_kept
        }
    }, enabled = !busy) { Text(stringResource(R.string.me_cover_remove)) }
    message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
}
