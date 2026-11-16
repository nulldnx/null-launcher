package com.nulldnx.launcher.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.nulldnx.launcher.R
import com.nulldnx.launcher.data.AppRepository
import com.nulldnx.launcher.data.ContactRepository
import com.nulldnx.launcher.databinding.ActivityMainBinding
import com.nulldnx.launcher.databinding.DialogContactActionsBinding
import com.nulldnx.launcher.databinding.DialogSettingsBinding
import com.nulldnx.launcher.model.AppInfo
import com.nulldnx.launcher.model.ContactInfo
import com.nulldnx.launcher.model.SearchResult
import com.nulldnx.launcher.util.ClickToChatHelper
import com.nulldnx.launcher.util.MathEvaluator
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appRepository: AppRepository
    private lateinit var contactRepository: ContactRepository
    private lateinit var prefs: SharedPreferences
    private lateinit var searchAdapter: SearchAdapter

    private var allVisibleApps: List<AppInfo> = emptyList()

    companion object {
        private const val PREFS_NAME = "null_launcher_prefs"
        private const val KEY_THEME = "pref_theme"
        private const val KEY_FULLSCREEN = "pref_fullscreen"
    }

    private val requestContactsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                // Refresh current search if any
                val query = binding.etSearch.text.toString()
                if (query.isNotBlank()) {
                    performSearch(query)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Apply saved theme & fullscreen
        applySavedTheme()

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        appRepository = AppRepository(this)
        contactRepository = ContactRepository(this)

        applyFullscreen(prefs.getBoolean(KEY_FULLSCREEN, false))
        setupRecyclerView()
        setupListeners()
        loadApps()
    }

    override fun onResume() {
        super.onResume()
        // Refresh visible apps in case any were hidden/unhidden or installed
        loadApps()
        val query = binding.etSearch.text.toString()
        if (query.isNotBlank()) {
            performSearch(query)
        }
    }

    private fun applySavedTheme() {
        val isDark = prefs.getBoolean(KEY_THEME, true)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    private fun applyFullscreen(enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val controller = window.insetsController
            if (controller != null) {
                if (enable) {
                    controller.hide(WindowInsets.Type.statusBars())
                    controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    controller.show(WindowInsets.Type.statusBars())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            if (enable) {
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
            } else {
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }

    private fun setupRecyclerView() {
        searchAdapter = SearchAdapter(
            onAppClicked = { app ->
                appRepository.launchApp(this, app)
                clearSearch()
            },
            onContactClicked = { contact ->
                showContactActionsDialog(contact)
            },
            onWhatsAppClicked = { intlNumber ->
                ClickToChatHelper.openWhatsApp(this, intlNumber)
            },
            onTelegramClicked = { intlNumber ->
                ClickToChatHelper.openTelegram(this, intlNumber)
            },
            onCallClicked = { intlNumber ->
                ClickToChatHelper.openDialer(this, intlNumber)
            },
            onSmsClicked = { intlNumber ->
                ClickToChatHelper.openSms(this, intlNumber)
            },
            onCalculatorClicked = { result ->
                copyToClipboard("Resultado", result)
                binding.etSearch.setText(result)
                binding.etSearch.setSelection(result.length)
            },
            onWebSearchClicked = { query ->
                openWebSearch(query)
            },
            onChipClicked = { chipId ->
                if (chipId == "hidden_apps") {
                    startActivity(Intent(this, HiddenAppsActivity::class.java))
                    clearSearch()
                }
            }
        )

        val layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvSearchResults.layoutManager = layoutManager
        binding.rvSearchResults.adapter = searchAdapter
    }

    private fun setupListeners() {
        val density = resources.displayMetrics.density
        val swipeThreshold = (35 * density).toInt()
        val swipeVelocityThreshold = (35 * density).toInt()

        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val diffY = e2.y - e1.y
                val diffX = e2.x - e1.x

                // Swipe up: finger moves upwards (diffY is negative)
                if (diffY < -swipeThreshold && Math.abs(diffY) > Math.abs(diffX) && Math.abs(velocityY) > swipeVelocityThreshold) {
                    openKeyboardAndFocusSearch()
                    return true
                }
                return false
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (e1 != null) {
                    val diffY = e2.y - e1.y
                    val diffX = e2.x - e1.x
                    if (diffY < -swipeThreshold && Math.abs(diffY) > Math.abs(diffX) * 1.2) {
                        openKeyboardAndFocusSearch()
                        return true
                    }
                }
                return false
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                hideKeyboard()
                binding.etSearch.clearFocus()
                return true
            }
        })

        binding.viewDismiss.setOnTouchListener { v, event ->
            if (gestureDetector.onTouchEvent(event)) {
                true
            } else {
                v.performClick()
                false
            }
        }

        binding.btnClear.setOnClickListener {
            clearSearch()
        }

        binding.btnSettings.setOnClickListener {
            showSettingsDialog()
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString() ?: ""
                if (query.isBlank()) {
                    binding.btnClear.visibility = View.GONE
                    binding.rvSearchResults.visibility = View.GONE
                    searchAdapter.submitList(emptyList())
                } else {
                    binding.btnClear.visibility = View.VISIBLE
                    binding.rvSearchResults.visibility = View.VISIBLE
                    performSearch(query)
                }
            }
        })
    }

    private fun loadApps() {
        allVisibleApps = appRepository.getVisibleApps()
    }

    private fun performSearch(query: String) {
        val trimmed = query.trim()
        val results = mutableListOf<SearchResult>()

        // 1. Direct Phone Number Detection (Click to Chat)
        if (ClickToChatHelper.isPossiblePhoneNumber(trimmed)) {
            val parsed = ClickToChatHelper.parsePhoneNumber(trimmed)
            results.add(
                SearchResult.ClickToChatCard(
                    rawInput = trimmed,
                    formattedNumber = parsed.formattedDisplay,
                    internationalNumber = parsed.internationalDigits,
                    countryLabel = parsed.country
                )
            )
        }

        // 2. Inline Calculator Expression
        if (MathEvaluator.isMathExpression(trimmed)) {
            val calcResult = MathEvaluator.evaluate(trimmed)
            if (calcResult != null) {
                results.add(SearchResult.CalculatorItem(trimmed, calcResult))
            }
        }

        // 3. Hidden Apps Chip (triggers on "hid", "hidden", "ocultas", "oculta")
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("hid") || lower.startsWith("ocul")) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "hidden_apps",
                    label = getString(R.string.chip_hidden_apps),
                    iconRes = R.drawable.ic_lock
                )
            )
        }

        // 4. Contact Search (if permission granted or ask)
        if (trimmed.length >= 2 && !trimmed.all { it.isDigit() }) {
            if (contactRepository.hasPermission()) {
                val contacts = contactRepository.searchContacts(trimmed, limit = 5)
                for (c in contacts) {
                    results.add(SearchResult.ContactItem(c))
                }
            } else if (!hasAskedContactsPermission) {
                hasAskedContactsPermission = true
                requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }

        // 5. App Search (Matching installed visible apps)
        val matchingApps = allVisibleApps.filter {
            it.label.contains(trimmed, ignoreCase = true)
        }.take(5)

        for (app in matchingApps) {
            results.add(SearchResult.AppItem(app))
        }

        // 6. Web Search Fallback
        results.add(SearchResult.WebSearchItem(trimmed))

        searchAdapter.submitList(results)
    }

    private var hasAskedContactsPermission = false

    private fun showContactActionsDialog(contact: ContactInfo) {
        val dialogBinding = DialogContactActionsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.tvContactDialogName.text = contact.name
        val parsed = ClickToChatHelper.parsePhoneNumber(contact.phoneNumber)
        dialogBinding.tvContactDialogPhone.text = parsed.formattedDisplay

        dialogBinding.btnContactWhatsapp.setOnClickListener {
            ClickToChatHelper.openWhatsApp(this, parsed.internationalDigits)
            dialog.dismiss()
        }

        dialogBinding.btnContactTelegram.setOnClickListener {
            ClickToChatHelper.openTelegram(this, parsed.internationalDigits)
            dialog.dismiss()
        }

        dialogBinding.btnContactCall.setOnClickListener {
            ClickToChatHelper.openDialer(this, parsed.formattedDisplay)
            dialog.dismiss()
        }

        dialogBinding.btnContactSms.setOnClickListener {
            ClickToChatHelper.openSms(this, parsed.formattedDisplay)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showSettingsDialog() {
        val dialogBinding = DialogSettingsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val isDark = prefs.getBoolean(KEY_THEME, true)
        val isFullscreen = prefs.getBoolean(KEY_FULLSCREEN, false)

        dialogBinding.switchDarkMode.isChecked = isDark
        dialogBinding.switchFullScreen.isChecked = isFullscreen

        dialogBinding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_THEME, isChecked).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            dialog.dismiss()
        }

        dialogBinding.switchFullScreen.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_FULLSCREEN, isChecked).apply()
            applyFullscreen(isChecked)
        }

        dialogBinding.btnOpenHiddenApps.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, HiddenAppsActivity::class.java))
        }

        dialogBinding.btnSetDefaultLauncher.setOnClickListener {
            dialog.dismiss()
            requestDefaultLauncher()
        }

        dialog.show()
    }

    private fun requestDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                if (!roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                    val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                    startActivity(intent)
                    return
                }
            }
        }

        try {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS)
            startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Abre Ajustes > Aplicaciones predeterminadas > Launcher", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openWebSearch(query: String) {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir el navegador", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(this, "Copiado: $text", Toast.LENGTH_SHORT).show()
    }

    private fun openKeyboardAndFocusSearch() {
        binding.etSearch.requestFocus()
        binding.etSearch.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(binding.etSearch, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun clearSearch() {
        binding.etSearch.setText("")
        binding.rvSearchResults.visibility = View.GONE
        hideKeyboard()
        binding.etSearch.clearFocus()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (binding.etSearch.text.isNotBlank()) {
            clearSearch()
        } else {
            // Stay on home
        }
    }
}
