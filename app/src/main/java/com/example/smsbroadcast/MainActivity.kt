package com.example.smsbroadcast

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

class MainActivity : ComponentActivity() {

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                SmsApp(
                    askPermissions = {
                        val perms = mutableListOf(
                            Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_CONTACTS
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                            perms += Manifest.permission.POST_NOTIFICATIONS
                        permLauncher.launch(perms.toTypedArray())
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsApp(askPermissions: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // numbers: list of pairs (number, name)
    var recipients by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var message by remember { mutableStateOf(ListStore.loadMessage(context)) }
    var delayMs by remember { mutableStateOf(ListStore.loadDelay(context)) }

    var newNumber by remember { mutableStateOf("") }
    var showContacts by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var contactSearch by remember { mutableStateOf("") }

    var sending by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0 to 0) }
    var sentNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var failedNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastStatus by remember { mutableStateOf("") }

    var showHistory by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }

    // بارگذاری نام مخاطبین برای شماره‌های ذخیره‌شده قبلی
    LaunchedEffect(Unit) {
        val savedNumbers = ListStore.loadNumbers(context)
        if (savedNumbers.isNotEmpty() && recipients.isEmpty()) {
            val allContacts = withContext(Dispatchers.IO) {
                ContactsHelper.loadContacts(context)
            }
            contacts = allContacts
            val map = allContacts.associateBy({ ContactsHelper.normalizeNumber(it.number) }, { it.name })
            recipients = savedNumbers.map { num ->
                val n = ContactsHelper.normalizeNumber(num)
                n to (map[n] ?: "")
            }
        }
    }

    LaunchedEffect(recipients, message, delayMs) {
        ListStore.save(context, recipients.map { it.first }, message, delayMs)
    }

    fun hasSms(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.SEND_SMS
    ) == PackageManager.PERMISSION_GRANTED

    fun displayLabel(pair: Pair<String, String>): String {
        return if (pair.second.isBlank() || pair.second == "بدون نام") pair.first
        else "${pair.second} (${pair.first})"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("دعوت به قرآن خوانی میلاجرد", fontSize = 16.sp) },
                actions = {
                    IconButton(onClick = {
                        history = HistoryStore.load(context)
                        showHistory = true
                    }) {
                        Icon(Icons.Default.History, "تاریخچه")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("مخاطبین (${recipients.size})", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            contacts = withContext(Dispatchers.IO) {
                                ContactsHelper.loadContacts(context)
                            }
                            showContacts = true
                        }
                    }) { Text("انتخاب از مخاطبین") }
                    if (recipients.isNotEmpty()) {
                        TextButton(onClick = { recipients = emptyList() }) { Text("پاک") }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newNumber,
                    onValueChange = { newNumber = it },
                    label = { Text("افزودن شماره") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                IconButton(onClick = {
                    val n = ContactsHelper.normalizeNumber(newNumber)
                    if (n.length >= 10 && recipients.none { it.first == n }) {
                        val match = contacts.firstOrNull { ContactsHelper.normalizeNumber(it.number) == n }
                        recipients = recipients + (n to (match?.name ?: ""))
                        newNumber = ""
                    } else {
                        Toast.makeText(context, "شماره نامعتبر یا تکراری", Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(Icons.Default.Add, "افزودن") }
            }

            if (recipients.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(recipients) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                if (pair.second.isNotBlank() && pair.second != "بدون نام") {
                                    Text(pair.second, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(pair.first, fontSize = if (pair.second.isNotBlank()) 12.sp else 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = { recipients = recipients - pair },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Default.Delete, "حذف") }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text("متن پیام", fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp),
                placeholder = { Text("متن پیام...") }
            )
            Text(
                "${message.length} کاراکتر • ${(message.length + 159) / 160} بخش",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("تأخیر بین پیام‌ها: ${delayMs / 1000} ثانیه", fontWeight = FontWeight.Bold)
            Slider(
                value = delayMs.toFloat(),
                onValueChange = { delayMs = it.toLong() },
                valueRange = 500f..10000f,
                steps = 9
            )

            Button(
                onClick = {
                    if (!hasSms()) {
                        askPermissions()
                        return@Button
                    }
                    if (recipients.isEmpty()) {
                        Toast.makeText(context, "شماره‌ای وارد نشده", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (message.isBlank()) {
                        Toast.makeText(context, "متن پیام خالی است", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    sending = true
                    progress = 0 to recipients.size
                    sentNames = emptyList(); failedNames = emptyList(); lastStatus = ""

                    SmsSender(context).sendAll(
                        numbers = recipients,
                        message = message,
                        delayMs = delayMs,
                        onProgress = { idx, total, res ->
                            scope.launch {
                                progress = idx to total
                                lastStatus = if (res.success) "✓ ${res.displayName}" else "✗ ${res.displayName}"
                            }
                        },
                        onDone = { sNames, fNames ->
                            scope.launch {
                                sending = false
                                sentNames = sNames
                                failedNames = fNames
                                lastStatus = "پایان: موفق ${sNames.size} / ناموفق ${fNames.size}"
                                HistoryStore.save(
                                    context,
                                    HistoryItem(
                                        date = HistoryStore.toPersianDate(Date()),
                                        message = message,
                                        sentNames = sNames,
                                        failedNames = fNames
                                    )
                                )
                            }
                        }
                    )
                },
                enabled = !sending,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("در حال ارسال ${progress.first}/${progress.second}")
                } else {
                    Text("ارسال پیامک (${recipients.size})")
                }
            }

            if (lastStatus.isNotEmpty()) {
                Text(lastStatus, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }

            if (!sending && (sentNames.isNotEmpty() || failedNames.isNotEmpty())) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (sentNames.isNotEmpty()) {
                        item {
                            Text("موفق (${sentNames.size}):", fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        items(sentNames) { name ->
                            Text("✓ $name", fontSize = 13.sp)
                        }
                    }
                    if (failedNames.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("ناموفق (${failedNames.size}):", fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error)
                        }
                        items(failedNames) { name ->
                            Text("✗ $name", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    // دیالوگ انتخاب مخاطبین
    if (showContacts) {
        val filtered = contacts.filter {
            contactSearch.isBlank() ||
                it.name.contains(contactSearch, true) ||
                it.number.contains(contactSearch)
        }.take(200)

        AlertDialog(
            onDismissRequest = { showContacts = false },
            title = { Text("انتخاب مخاطبین") },
            text = {
                Column {
                    OutlinedTextField(
                        value = contactSearch,
                        onValueChange = { contactSearch = it },
                        label = { Text("جستجو...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                        items(filtered) { c ->
                            val normalized = ContactsHelper.normalizeNumber(c.number)
                            val exists = recipients.any { it.first == normalized }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = exists,
                                    onCheckedChange = { checked ->
                                        recipients = if (checked)
                                            recipients + (normalized to c.name)
                                        else
                                            recipients.filterNot { it.first == normalized }
                                    }
                                )
                                Column {
                                    Text(c.name, fontWeight = FontWeight.Medium)
                                    Text(
                                        c.number,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContacts = false }) { Text("بستن") }
            }
        )
    }

    // دیالوگ تاریخچه
    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("تاریخچه ارسال‌ها") },
            text = {
                if (history.isEmpty()) {
                    Text("هنوز پیامی ارسال نشده.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 500.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(history) { h ->
                            Column {
                                Text(h.date, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(h.message.take(80) + if (h.message.length > 80) "..." else "",
                                    fontSize = 12.sp)
                                Text("موفق: ${h.sentNames.size} | ناموفق: ${h.failedNames.size}",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                if (h.sentNames.isNotEmpty()) {
                                    Text("✓ " + h.sentNames.joinToString("، "),
                                        fontSize = 11.sp)
                                }
                                if (h.failedNames.isNotEmpty()) {
                                    Text("✗ " + h.failedNames.joinToString("، "),
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                }
                                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("بستن") }
            }
        )
    }
}
