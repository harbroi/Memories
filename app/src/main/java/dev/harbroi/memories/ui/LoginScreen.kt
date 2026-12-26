package dev.harbroi.memories.ui

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import dev.harbroi.memories.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.harbroi.memories.telegram.AuthStep
import java.util.Locale

@Composable
fun LoginScreen(
    authStep: AuthStep,
    authError: String?,
    onSendPhone: (String) -> Unit,
    onSendCode: (String) -> Unit,
    onSendPassword: (String) -> Unit,
    onSendEmail: (String) -> Unit,
    onSendEmailCode: (String) -> Unit,
    onChangeNumber: () -> Unit
) {
    val context = LocalContext.current
    val allCountries = remember { buildAllCountries() }
    var input by remember(authStep) { mutableStateOf("") }
    var isSubmitting by remember(authStep, authError) { mutableStateOf(false) }
    var selectedCountry by remember {
        mutableStateOf(detectCurrentCountry(context, allCountries))
    }
    var showCountryDialog by remember { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Image(
                painter = painterResource(id = R.drawable.login_banner),
                contentDescription = "Memories",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(2f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Memories",
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

            if (authStep == AuthStep.Loading) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Connecting to Telegram...", style = MaterialTheme.typography.bodyMedium)
            } else {
                val label = when (authStep) {
                    AuthStep.Phone -> "Phone Number"
                    AuthStep.Code -> "Verification Code"
                    AuthStep.Password -> "2FA Password"
                    AuthStep.Email -> "Email Address"
                    AuthStep.EmailCode -> "Email Verification Code"
                    else -> ""
                }
                val keyboardType = when (authStep) {
                    AuthStep.Phone -> KeyboardType.Phone
                    AuthStep.Code, AuthStep.EmailCode -> KeyboardType.Number
                    AuthStep.Password -> KeyboardType.Password
                    AuthStep.Email -> KeyboardType.Email
                    else -> KeyboardType.Text
                }

                if (authStep == AuthStep.Code) {
                    Text(
                        text = "A verification code has been sent to your Telegram account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (authStep == AuthStep.Phone) {
                    Text(
                        text = "Enter the phone number of your registered Telegram account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "Country",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            OutlinedButton(
                                onClick = { showCountryDialog = true },
                                shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
                                modifier = Modifier.height(56.dp)
                            ) {
                                Text("${selectedCountry.flag} ${selectedCountry.dialCode}")
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select country")
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Phone",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = { Text("Your phone number") },
                                singleLine = true,
                                shape = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (showCountryDialog) {
                        var countryQuery by remember { mutableStateOf("") }
                        val filteredCountries = remember(countryQuery, allCountries) {
                            if (countryQuery.isBlank()) allCountries
                            else allCountries.filter {
                                it.name.contains(countryQuery, ignoreCase = true) ||
                                    it.dialCode.contains(countryQuery)
                            }
                        }
                        AlertDialog(
                            onDismissRequest = { showCountryDialog = false },
                            title = { Text("Select Country") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = countryQuery,
                                        onValueChange = { countryQuery = it },
                                        placeholder = { Text("Search country or code") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    LazyColumn(modifier = Modifier.height(320.dp)) {
                                        items(filteredCountries, key = { it.iso }) { country ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedCountry = country
                                                        showCountryDialog = false
                                                    }
                                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${country.flag} ${country.name}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = country.dialCode,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showCountryDialog = false }) {
                                    Text("Close")
                                }
                            }
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                        visualTransformation = if (authStep == AuthStep.Password) {
                            PasswordVisualTransformation()
                        } else {
                            androidx.compose.ui.text.input.VisualTransformation.None
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = formatAuthError(authError),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        isSubmitting = true
                        when (authStep) {
                            AuthStep.Phone -> {
                                val trimmed = input.trim()
                                onSendPhone(
                                    if (trimmed.startsWith("+")) trimmed
                                    else "${selectedCountry.dialCode}$trimmed"
                                )
                            }
                            AuthStep.Code -> onSendCode(input)
                            AuthStep.Password -> onSendPassword(input)
                            AuthStep.Email -> onSendEmail(input)
                            AuthStep.EmailCode -> onSendEmailCode(input)
                            else -> {}
                        }
                    },
                    enabled = input.isNotBlank() && !isSubmitting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Please wait...")
                    } else {
                        Text("Continue")
                    }
                }
                if (authStep == AuthStep.Code) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onChangeNumber) {
                        Text("Change Number")
                    }
                }
            }
            }
        }
    }
}

private fun formatAuthError(raw: String): String {
    val match = Regex("""retry after (\d+)""", RegexOption.IGNORE_CASE).find(raw) ?: return raw
    val totalSeconds = match.groupValues[1].toLongOrNull() ?: return raw
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val formatted = buildString {
        if (hours > 0L) append("${hours}h ")
        if (minutes > 0L || hours > 0L) append("${minutes}m")
        if (hours == 0L && minutes == 0L) append("${seconds}s")
    }.trim()
    return raw.replaceRange(match.range, "retry after $formatted")
}

private data class CountryCode(
    val iso: String,
    val flag: String,
    val name: String,
    val dialCode: String
)

private fun isoToFlag(iso: String): String {
    if (iso.length != 2) return ""
    val first = Character.codePointAt(iso.uppercase(), 0) - 0x41 + 0x1F1E6
    val second = Character.codePointAt(iso.uppercase(), 1) - 0x41 + 0x1F1E6
    return String(Character.toChars(first)) + String(Character.toChars(second))
}

private fun detectCurrentCountry(context: Context, countries: List<CountryCode>): CountryCode {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val iso = (tm?.networkCountryIso?.takeIf { it.length == 2 }
        ?: tm?.simCountryIso?.takeIf { it.length == 2 }
        ?: Locale.getDefault().country.takeIf { it.length == 2 }
        ?: "PH").uppercase()
    return countries.find { it.iso == iso }
        ?: countries.find { it.iso == "PH" }
        ?: countries.first()
}

private fun buildAllCountries(): List<CountryCode> {
    return Locale.getISOCountries().mapNotNull { iso ->
        val dial = ISO_DIAL_CODES[iso] ?: return@mapNotNull null
        val name = Locale("", iso).displayCountry.ifBlank { iso }
        CountryCode(iso = iso, flag = isoToFlag(iso), name = name, dialCode = dial)
    }.sortedBy { it.name }
}

private val ISO_DIAL_CODES = mapOf(
    "AF" to "+93", "AL" to "+355", "DZ" to "+213", "AS" to "+1684", "AD" to "+376",
    "AO" to "+244", "AI" to "+1264", "AG" to "+1268", "AR" to "+54", "AM" to "+374",
    "AW" to "+297", "AU" to "+61", "AT" to "+43", "AZ" to "+994", "BS" to "+1242",
    "BH" to "+973", "BD" to "+880", "BB" to "+1246", "BY" to "+375", "BE" to "+32",
    "BZ" to "+501", "BJ" to "+229", "BM" to "+1441", "BT" to "+975", "BO" to "+591",
    "BA" to "+387", "BW" to "+267", "BR" to "+55", "BN" to "+673", "BG" to "+359",
    "BF" to "+226", "BI" to "+257", "KH" to "+855", "CM" to "+237", "CA" to "+1",
    "CV" to "+238", "KY" to "+1345", "CF" to "+236", "TD" to "+235", "CL" to "+56",
    "CN" to "+86", "CO" to "+57", "KM" to "+269", "CG" to "+242", "CD" to "+243",
    "CK" to "+682", "CR" to "+506", "CI" to "+225", "HR" to "+385", "CU" to "+53",
    "CY" to "+357", "CZ" to "+420", "DK" to "+45", "DJ" to "+253", "DM" to "+1767",
    "DO" to "+1809", "EC" to "+593", "EG" to "+20", "SV" to "+503", "GQ" to "+240",
    "ER" to "+291", "EE" to "+372", "SZ" to "+268", "ET" to "+251", "FJ" to "+679",
    "FI" to "+358", "FR" to "+33", "GA" to "+241", "GM" to "+220", "GE" to "+995",
    "DE" to "+49", "GH" to "+233", "GI" to "+350", "GR" to "+30", "GL" to "+299",
    "GD" to "+1473", "GU" to "+1671", "GT" to "+502", "GN" to "+224", "GW" to "+245",
    "GY" to "+592", "HT" to "+509", "HN" to "+504", "HK" to "+852", "HU" to "+36",
    "IS" to "+354", "IN" to "+91", "ID" to "+62", "IR" to "+98", "IQ" to "+964",
    "IE" to "+353", "IL" to "+972", "IT" to "+39", "JM" to "+1876", "JP" to "+81",
    "JO" to "+962", "KZ" to "+7", "KE" to "+254", "KI" to "+686", "KP" to "+850",
    "KR" to "+82", "KW" to "+965", "KG" to "+996", "LA" to "+856", "LV" to "+371",
    "LB" to "+961", "LS" to "+266", "LR" to "+231", "LY" to "+218", "LI" to "+423",
    "LT" to "+370", "LU" to "+352", "MO" to "+853", "MG" to "+261", "MW" to "+265",
    "MY" to "+60", "MV" to "+960", "ML" to "+223", "MT" to "+356", "MH" to "+692",
    "MR" to "+222", "MU" to "+230", "MX" to "+52", "FM" to "+691", "MD" to "+373",
    "MC" to "+377", "MN" to "+976", "ME" to "+382", "MA" to "+212", "MZ" to "+258",
    "MM" to "+95", "NA" to "+264", "NR" to "+674", "NP" to "+977", "NL" to "+31",
    "NZ" to "+64", "NI" to "+505", "NE" to "+227", "NG" to "+234", "MK" to "+389",
    "NO" to "+47", "OM" to "+968", "PK" to "+92", "PW" to "+680", "PS" to "+970",
    "PA" to "+507", "PG" to "+675", "PY" to "+595", "PE" to "+51", "PH" to "+63",
    "PL" to "+48", "PT" to "+351", "PR" to "+1787", "QA" to "+974", "RO" to "+40",
    "RU" to "+7", "RW" to "+250", "KN" to "+1869", "LC" to "+1758", "VC" to "+1784",
    "WS" to "+685", "SM" to "+378", "ST" to "+239", "SA" to "+966", "SN" to "+221",
    "RS" to "+381", "SC" to "+248", "SL" to "+232", "SG" to "+65", "SK" to "+421",
    "SI" to "+386", "SB" to "+677", "SO" to "+252", "ZA" to "+27", "SS" to "+211",
    "ES" to "+34", "LK" to "+94", "SD" to "+249", "SR" to "+597", "SE" to "+46",
    "CH" to "+41", "SY" to "+963", "TW" to "+886", "TJ" to "+992", "TZ" to "+255",
    "TH" to "+66", "TL" to "+670", "TG" to "+228", "TO" to "+676", "TT" to "+1868",
    "TN" to "+216", "TR" to "+90", "TM" to "+993", "TV" to "+688", "UG" to "+256",
    "UA" to "+380", "AE" to "+971", "GB" to "+44", "US" to "+1", "UY" to "+598",
    "UZ" to "+998", "VU" to "+678", "VA" to "+379", "VE" to "+58", "VN" to "+84",
    "YE" to "+967", "ZM" to "+260", "ZW" to "+263"
)
