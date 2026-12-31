package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.BuildConfig
import com.kedevjimmy.pesatrack.R

@Composable
internal fun ProfileAboutPage(padding: PaddingValues, back: () -> Unit, open: (String) -> Unit) {
    var licences by rememberSaveable { mutableStateOf(false) }
    val update = rememberAppUpdateFlow()
    AppUpdateDialog(update)
    ProfilePage(stringResource(R.string.pro_about), padding, back, PlanPageHead(stringResource(R.string.abt_version), BuildConfig.VERSION_NAME, stringResource(R.string.abt_line))) {
        item {
            ProfileRows(
                ProfileItem(Icons.Rounded.SystemUpdate, stringResource(R.string.upd_check), stringResource(R.string.upd_check_line), { update.check(quiet = false) }),
                ProfileItem(Icons.Rounded.VerifiedUser, stringResource(R.string.prv_policy), stringResource(R.string.abt_policy_line), { open("policy") }),
                ProfileItem(Icons.Rounded.Description, stringResource(R.string.prv_terms), stringResource(R.string.abt_terms_line), { open("terms") }),
                ProfileItem(Icons.Rounded.Lightbulb, stringResource(R.string.abt_guidance), stringResource(R.string.abt_guidance_line), { open("financial_notice") }),
                ProfileItem(Icons.Rounded.Code, stringResource(R.string.abt_licences), stringResource(R.string.abt_licences_line), { licences = !licences })
            )
            if (licences) Text(stringResource(R.string.abt_licences_text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item { ProfileHint(stringResource(R.string.abt_made), Icons.Rounded.Info) }
    }
}
