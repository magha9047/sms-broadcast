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

    var numbers by remember { mutableStateOf(ListStore.loadNumbers(context)) }
    var message by remember { mutableStateOf(ListStore.loadMessage(context)) }
    var delayMs by remember { mutableStateOf(ListStore.loadDelay(context)) }

    var newNumber by remember { mutableStateOf("") }
    var showContacts by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var contactSearch by remember { mutableStateOf("") }

    var sending by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0 to 0) }
    var sentCount by remember { mutableStateOf(0) }
    var failedCount by remember { mutableStateOf(0) }
    var lastStatus by remember { mutableStateOf("") }

    fun hasSms(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.SEND_SMS
    ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(numbers, message, delayMs) {
        ListStore.save(context, numbers, message, delayMs)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("ارسال پیامک گروهی") }) }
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
                Text("شماره‌ها (${numbers.size})", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            contacts = withContext(Dispatchers.IO) {
                                ContactsHelper.loadContacts(context)
                            }
                            showContacts = true
                        }
                    }) { Text("انتخاب از مخاطبین") }
                    if (numbers.isNotEmpty()) {
                        TextButton(onClick = { numbers = emptyList() }) { Text("پاک") }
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
                    if (n.length >= 10 && !numbers.contains(n)) {
                        numbers = numbers + n
                        newNumber = ""
                    } else {
                        Toast.makeText(context, "شماره نامعتبر یا تکراری", Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(Icons.Default.Add, "افزودن") }
            }

            if (numbers.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(numbers) { num ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(num, fontSize = 14.sp)
                            IconButton(
                                onClick = { numbers = numbers - num },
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
                    if (numbers.isEmpty()) {
                        Toast.makeText(context, "شماره‌ای وارد نشده", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (message.isBlank()) {
                        Toast.makeText(context, "متن پیام خالی است", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    sending = true
                    progress = 0 to numbers.size
                    sentCount = 0; failedCount = 0; lastStatus = ""

                    SmsSender(context).sendAll(
                        numbers = numbers,
                        message = message,
                        delayMs = delayMs,
                        onProgress = { idx, total, res ->
                            scope.launch {
                                progress = idx to total
                                lastStatus = if (res.success) "✓ ${res.number}" else "✗ ${res.number}"
                            }
                        },
                        onDone = { s, f ->
                            scope.launch {
                                sending = false
                                sentCount = s; failedCount = f
                                lastStatus = "پایان: موفق $s / ناموفق $f"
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
                    Text("ارسال پیامک (${numbers.size})")
                }
            }

            if (lastStatus.isNotEmpty()) {
                Text(lastStatus, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
            if (!sending && (sentCount > 0 || failedCount > 0)) {
                Text("موفق: $sentCount  |  ناموفق: $failedCount", fontWeight = FontWeight.Bold)
            }
        }
    }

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
                            val exists = numbers.contains(c.number)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = exists,
                                    onCheckedChange = { checked ->
                                        numbers = if (checked) numbers + c.number
                                        else numbers - c.number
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
}