package com.example.famekodriver.customer

import android.content.Intent
import android.os.Bundle

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import com.example.famekodriver.core.utils.ImageLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CustomerSignupActivity : ComponentActivity() {
    private lateinit var sessionManager: SessionManager
    private val repository = DriverRepository.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)

        val googleName = intent.getStringExtra("google_name") ?: ""
        val googleEmail = intent.getStringExtra("google_email")
        val isGoogleAuth = googleEmail != null

        if (isGoogleAuth) {
            Toast.makeText(this, "Signed in as $googleEmail. Please complete your profile.", Toast.LENGTH_LONG).show()
        }

        setContent {
            var name by remember { mutableStateOf(googleName) }
            var email by remember { mutableStateOf(googleEmail ?: "") }
            var phone by remember { mutableStateOf("") }
            var region by remember { mutableStateOf("") }
            var address by remember { mutableStateOf("") }
            var password by remember { mutableStateOf(if (isGoogleAuth) "GOOGLE_AUTH" else "") }
            var confirmPassword by remember { mutableStateOf(if (isGoogleAuth) "GOOGLE_AUTH" else "") }
            var isTermsAccepted by remember { mutableStateOf(true) }
            var isLoading by remember { mutableStateOf(false) }

            CustomerSignupScreen(
                name = name,
                onNameChange = { name = it },
                email = email,
                onEmailChange = { email = it },
                isEmailLocked = isGoogleAuth,
                phone = phone,
                onPhoneChange = { phone = it },
                region = region,
                onRegionChange = { region = it },
                address = address,
                onAddressChange = { address = it },
                password = password,
                onPasswordChange = { password = it },
                confirmPassword = confirmPassword,
                onConfirmPasswordChange = { confirmPassword = it },
                isPasswordFieldsHidden = isGoogleAuth,
                isTermsAccepted = isTermsAccepted,
                onTermsAcceptedChange = { isTermsAccepted = it },
                isLoading = isLoading,
                onTermsClick = {
                    startActivity(Intent(this, TermsAndConditionsActivity::class.java))
                },
                onSignupClick = {
                    if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty() || region.isEmpty()) {
                        Toast.makeText(this, "Please fill all required fields", Toast.LENGTH_SHORT).show()
                        return@CustomerSignupScreen
                    }

                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        Toast.makeText(this, "Please enter a valid email", Toast.LENGTH_SHORT).show()
                        return@CustomerSignupScreen
                    }

                    if (password != confirmPassword) {
                        Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                        return@CustomerSignupScreen
                    }

                    if (!isTermsAccepted) {
                        Toast.makeText(this, "Please agree to terms and conditions", Toast.LENGTH_SHORT).show()
                        return@CustomerSignupScreen
                    }

                    isLoading = true
                    lifecycleScope.launch {
                        val googleUid = intent.getStringExtra("google_uid")
                        val normalizedPhone = normalizePhone(phone)
                        repository.customerRegister(name, email, normalizedPhone, address, password, region = region, firebaseUid = googleUid)
                            .onSuccess {
                                Toast.makeText(this@CustomerSignupActivity, "Account created successfully", Toast.LENGTH_LONG).show()
                                
                                repository.customerLoginByPhone(normalizedPhone, password).onSuccess { (id, customerName) ->
                                    sessionManager.saveSession(id, customerName)
                                    val intent = Intent().setClassName(this@CustomerSignupActivity, "com.example.famekodriver.customer.CustomerMapActivity")
                                    startActivity(intent)
                                    finishAffinity()
                                }.onFailure { error ->
                                    isLoading = false
                                    Toast.makeText(this@CustomerSignupActivity, "Auto-login failed: ${error.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                            .onFailure { error ->
                                isLoading = false
                                Toast.makeText(this@CustomerSignupActivity, "Signup failed: ${error.message}", Toast.LENGTH_LONG).show()
                            }
                    }
                },
                onLoginClick = {
                    finish()
                }
            )
        }
    }

    private fun normalizePhone(phone: String): String {
        var cleaned = phone.trim().replace(" ", "").replace("-", "")
        if (cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1)
        }
        return if (cleaned.startsWith("+")) cleaned else "+233$cleaned"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerSignupScreen(
    name: String,
    onNameChange: (String) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    isEmailLocked: Boolean,
    phone: String,
    onPhoneChange: (String) -> Unit,
    region: String,
    onRegionChange: (String) -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    confirmPassword: String,
    onConfirmPasswordChange: (String) -> Unit,
    isPasswordFieldsHidden: Boolean,
    isTermsAccepted: Boolean,
    onTermsAcceptedChange: (Boolean) -> Unit,
    isLoading: Boolean,
    onTermsClick: () -> Unit,
    onSignupClick: () -> Unit,
    onLoginClick: () -> Unit
) {
    val images = remember {
        listOf(
            ImageLinks.CUSTOMER_SIGNUP_CAROUSEL_1,
            ImageLinks.CUSTOMER_SIGNUP_CAROUSEL_2
        )
    }
    val pagerState = rememberPagerState(pageCount = { images.size })

    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            val nextPage = (pagerState.currentPage + 1) % images.size
            pagerState.animateScrollToPage(nextPage)
        }
    }

    val regions = remember {
        listOf(
            "Ahafo", "Ashanti", "Bono", "Bono East", "Central", "Eastern",
            "Greater Accra", "Northern", "North East", "Oti", "Savannah",
            "Upper East", "Upper West", "Volta", "Western", "Western North"
        )
    }

    var isRegionSheetOpen by remember { mutableStateOf(false) }
    var regionSearchQuery by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isConfirmPasswordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F9FB))
    ) {
        // Top Carousel Header Section
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(Color(0xFF001A3F))
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                AsyncImage(
                    model = images[page],
                    contentDescription = "Signup Carousel ${page + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Form Card Container Overlapping Top Carousel
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 200.dp),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = Color(0xFFF8F9FB)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Text(
                    text = "Create Your Account",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A1C1E)
                )

                Text(
                    text = "Join the movement",
                    fontSize = 16.sp,
                    color = Color(0xFF44474E),
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Full Name Input Field
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text("Full Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFE1E2E8),
                        unfocusedContainerColor = Color(0xFFE1E2E8),
                        disabledContainerColor = Color(0xFFE1E2E8),
                        focusedBorderColor = Color(0xFF004E89),
                        unfocusedBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Email Address Input Field
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    label = { Text("Email Address") },
                    enabled = !isEmailLocked,
                    supportingText = if (isEmailLocked) { { Text("Verified via Google") } } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFE1E2E8),
                        unfocusedContainerColor = Color(0xFFE1E2E8),
                        disabledContainerColor = Color(0xFFD6D7DC),
                        focusedBorderColor = Color(0xFF004E89),
                        unfocusedBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Phone Number Input Field
                OutlinedTextField(
                    value = phone,
                    onValueChange = onPhoneChange,
                    label = { Text("Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFE1E2E8),
                        unfocusedContainerColor = Color(0xFFE1E2E8),
                        focusedBorderColor = Color(0xFF004E89),
                        unfocusedBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isPasswordFieldsHidden) {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Password Field
                    OutlinedTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = { Text("Create Password") },
                        singleLine = true,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = Color(0xFF44474E)
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFE1E2E8),
                            unfocusedContainerColor = Color(0xFFE1E2E8),
                            focusedBorderColor = Color(0xFF004E89),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Confirm Password Field
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = onConfirmPasswordChange,
                        label = { Text("Confirm Password") },
                        singleLine = true,
                        visualTransformation = if (isConfirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }) {
                                Icon(
                                    imageVector = if (isConfirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = Color(0xFF44474E)
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFE1E2E8),
                            unfocusedContainerColor = Color(0xFFE1E2E8),
                            focusedBorderColor = Color(0xFF004E89),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Select Region",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A1C1E)
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Modern Region Selector Field
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            regionSearchQuery = ""
                            isRegionSheetOpen = true
                        }
                ) {
                    OutlinedTextField(
                        value = if (region.isEmpty()) "Select Region" else region,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (region.isNotEmpty()) Color(0xFF004E89) else Color(0xFF74777F)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = Color(0xFF44474E)
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledContainerColor = Color(0xFFE1E2E8),
                            disabledBorderColor = Color.Transparent,
                            disabledTextColor = if (region.isEmpty()) Color(0xFF74777F) else Color(0xFF1A1C1E),
                            disabledLeadingIconColor = if (region.isNotEmpty()) Color(0xFF004E89) else Color(0xFF74777F),
                            disabledTrailingIconColor = Color(0xFF44474E)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Default Address Field
                OutlinedTextField(
                    value = address,
                    onValueChange = onAddressChange,
                    label = { Text("Default Address (Optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFE1E2E8),
                        unfocusedContainerColor = Color(0xFFE1E2E8),
                        focusedBorderColor = Color(0xFF004E89),
                        unfocusedBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Checkbox Terms
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isTermsAccepted,
                        onCheckedChange = onTermsAcceptedChange,
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF004E89))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val termsText = buildAnnotatedString {
                        append("I agree to ")
                        withStyle(style = SpanStyle(color = Color(0xFF004E89), fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
                            append("terms and conditions")
                        }
                    }
                    Text(
                        text = termsText,
                        fontSize = 12.sp,
                        color = Color(0xFF44474E),
                        modifier = Modifier.clickable { onTermsClick() }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Submit Button
                Button(
                    onClick = onSignupClick,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF004E89),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Text(
                            text = "Create Account",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Login Link
                val annotatedLoginText = buildAnnotatedString {
                    append("Already have an account? ")
                    withStyle(style = SpanStyle(color = Color(0xFF004E89), fontWeight = FontWeight.Bold)) {
                        append("Sign In")
                    }
                }
                Text(
                    text = annotatedLoginText,
                    fontSize = 14.sp,
                    color = Color(0xFF44474E),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLoginClick() }
                        .padding(8.dp)
                )
            }
        }

        // Modern Material 3 Modal Bottom Sheet for Region Selection
        if (isRegionSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { isRegionSheetOpen = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    // Sheet Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Select Region",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1A1C1E)
                            )
                            Text(
                                text = "Choose your region in Ghana",
                                fontSize = 14.sp,
                                color = Color(0xFF74777F)
                            )
                        }
                        IconButton(onClick = { isRegionSheetOpen = false }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFF44474E)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Region Search Filter Bar
                    OutlinedTextField(
                        value = regionSearchQuery,
                        onValueChange = { regionSearchQuery = it },
                        placeholder = { Text("Search region...", color = Color(0xFF74777F)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = Color(0xFF74777F)
                            )
                        },
                        trailingIcon = if (regionSearchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { regionSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear",
                                        tint = Color(0xFF74777F)
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFF0F4F8),
                            unfocusedContainerColor = Color(0xFFF0F4F8),
                            focusedBorderColor = Color(0xFF004E89),
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = Color(0xFF1A1C1E),
                            unfocusedTextColor = Color(0xFF1A1C1E)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Filtered Region List Items
                    val filteredRegions = remember(regionSearchQuery) {
                        regions.filter { it.contains(regionSearchQuery, ignoreCase = true) }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredRegions) { item ->
                            val isSelected = item == region
                            Surface(
                                onClick = {
                                    onRegionChange(item)
                                    isRegionSheetOpen = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Color(0xFFE3F2FD) else Color(0xFFF8F9FB),
                                border = if (isSelected) BorderStroke(1.5.dp, Color(0xFF004E89)) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = if (isSelected) Color(0xFF004E89) else Color(0xFF74777F),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = item,
                                            fontSize = 16.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color(0xFF004E89) else Color(0xFF1A1C1E)
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color(0xFF004E89)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}