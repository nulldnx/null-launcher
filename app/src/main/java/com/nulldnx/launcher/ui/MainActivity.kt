package com.nulldnx.launcher.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nulldnx.launcher.R
import com.nulldnx.launcher.data.AppRepository
import com.nulldnx.launcher.data.ContactRepository
import com.nulldnx.launcher.databinding.ActivityMainBinding
import com.nulldnx.launcher.databinding.DialogContactActionsBinding
import com.nulldnx.launcher.databinding.DialogThemePickerBinding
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
    private lateinit var gestureDetector: GestureDetector

    private var allVisibleApps: List<AppInfo> = emptyList()

    companion object {
        private const val PREFS_NAME = "null_launcher_prefs"
        private const val KEY_THEME = "pref_theme"
    }

    private val requestContactsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                val query = binding.etSearch.text.toString()
                if (query.isNotBlank()) {
                    performSearch(query)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Apply saved theme (Default Dark AMOLED)
        applySavedTheme()

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        appRepository = AppRepository(this)
        contactRepository = ContactRepository(this)

        setupRecyclerView()
        setupListeners()
        loadApps()
        updatePlaceholderStats()
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        updatePlaceholderStats()
        val query = binding.etSearch.text.toString()
        if (query.isNotBlank()) {
            performSearch(query)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::gestureDetector.isInitialized) {
            gestureDetector.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun applySavedTheme() {
        val isDark = prefs.getBoolean(KEY_THEME, true)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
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
                when (chipId) {
                    "hidden_apps" -> {
                        startActivity(Intent(this, HiddenAppsActivity::class.java))
                        clearSearch()
                    }
                    "theme_settings" -> {
                        showThemePickerDialog()
                    }
                }
            }
        )

        val layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvSearchResults.layoutManager = layoutManager
        binding.rvSearchResults.adapter = searchAdapter

        // Swipe down on results list dismisses keyboard
        binding.rvSearchResults.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy < -15) {
                    hideKeyboard()
                }
            }
        })
    }

    private fun setupListeners() {
        val density = resources.displayMetrics.density
        val swipeThreshold = (30 * density).toInt()
        val swipeVelocityThreshold = (25 * density).toInt()

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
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

                // Swipe UP (finger moves upwards) -> Open keyboard & focus search
                if (diffY < -swipeThreshold && Math.abs(diffY) > Math.abs(diffX) && Math.abs(velocityY) > swipeVelocityThreshold) {
                    openKeyboardAndFocusSearch()
                    return true
                }

                // Swipe DOWN (finger moves downwards) -> Hide keyboard & clear search focus
                if (diffY > swipeThreshold && Math.abs(diffY) > Math.abs(diffX) && Math.abs(velocityY) > swipeVelocityThreshold) {
                    hideKeyboard()
                    binding.etSearch.clearFocus()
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
                    // Swipe UP
                    if (diffY < -swipeThreshold && Math.abs(diffY) > Math.abs(diffX) * 1.5) {
                        openKeyboardAndFocusSearch()
                        return true
                    }
                    // Swipe DOWN
                    if (diffY > swipeThreshold && Math.abs(diffY) > Math.abs(diffX) * 1.5) {
                        hideKeyboard()
                        binding.etSearch.clearFocus()
                        return true
                    }
                }
                return false
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (binding.etSearch.hasFocus()) {
                    hideKeyboard()
                    binding.etSearch.clearFocus()
                } else {
                    openKeyboardAndFocusSearch()
                }
                return true
            }
        })

        binding.layoutHomePlaceholder.setOnClickListener {
            if (binding.etSearch.hasFocus()) {
                hideKeyboard()
                binding.etSearch.clearFocus()
            } else {
                openKeyboardAndFocusSearch()
            }
        }

        binding.btnClear.setOnClickListener {
            clearSearch()
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString() ?: ""
                if (query.isBlank()) {
                    binding.btnClear.visibility = View.GONE
                    binding.rvSearchResults.visibility = View.GONE
                    binding.layoutHomePlaceholder.visibility = View.VISIBLE
                    searchAdapter.submitList(emptyList())
                    updatePlaceholderStats()
                } else {
                    binding.btnClear.visibility = View.VISIBLE
                    binding.rvSearchResults.visibility = View.VISIBLE
                    binding.layoutHomePlaceholder.visibility = View.GONE
                    performSearch(query)
                }
            }
        })
    }

    private fun loadApps() {
        allVisibleApps = appRepository.getVisibleApps()
    }

    private fun updatePlaceholderStats() {
        binding.tvPlaceholderPkgs.text = "│ PKGS:  ${allVisibleApps.size} apps ready"

        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val isCharging = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) == BatteryManager.BATTERY_STATUS_CHARGING
        } else {
            false
        }
        val icon = if (isCharging) " ⚡" else ""
        if (level >= 0) {
            binding.tvPlaceholderBattery.text = "│ BATT:  $level%$icon"
        } else {
            binding.tvPlaceholderBattery.text = "│ BATT:  100%"
        }
    }

    /**
     * Bottom-to-Top Results Stacking:
     * In a RecyclerView with stackFromEnd = true:
     * - The first item in results (index 0) appears at the TOP of the screen.
     * - The last item in results (index results.size - 1) appears at the BOTTOM of the screen (closest to the search pill).
     *
     * Desired visual layout from BOTTOM to TOP:
     * 1. Search input (bottom)
     * 2. Matching Apps (immediately above input)
     * 3. Matching Contacts (above apps)
     * 4. Math calculation (if applicable) OR Web Search magnifying glass (at the top)
     * 5. Special action chips (at the very top)
     */
    private fun performSearch(query: String) {
        val trimmed = query.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val results = mutableListOf<SearchResult>()

        // 1. Special Action Chips (Topmost item)
        val isHiddenChip = lower.startsWith("hid") || lower.startsWith("ocul")
        val isThemeChip = lower.startsWith("tema") || lower.startsWith("theme")

        if (isHiddenChip) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "hidden_apps",
                    label = getString(R.string.chip_hidden_apps),
                    iconRes = R.drawable.ic_lock
                )
            )
        }

        if (isThemeChip) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "theme_settings",
                    label = getString(R.string.chip_theme),
                    iconRes = R.drawable.ic_theme
                )
            )
        }

        // 2. Math calculation IF applicable, OTHERWISE Web Search magnifying glass (At the top of results)
        val isMath = MathEvaluator.isMathExpression(trimmed)
        if (isMath) {
            val calcResult = MathEvaluator.evaluate(trimmed)
            if (calcResult != null) {
                results.add(SearchResult.CalculatorItem(trimmed, calcResult))
            }
        } else {
            results.add(SearchResult.WebSearchItem(trimmed))
        }

        // 3. Direct Phone Number Detection (Click to Chat card)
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

        // 4. Contacts (One above another, located above the apps)
        if (trimmed.length >= 2 && !trimmed.all { it.isDigit() }) {
            if (contactRepository.hasPermission()) {
                val contacts = contactRepository.searchContacts(trimmed, limit = 5)
                // Add in reverse so the best match is closer to the apps/thumb
                for (c in contacts.reversed()) {
                    results.add(SearchResult.ContactItem(c))
                }
            } else if (!hasAskedContactsPermission) {
                hasAskedContactsPermission = true
                requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }

        // 5. Apps (One above another, positioned closest to the bottom search input)
        val matchingApps = allVisibleApps.filter {
            it.label.contains(trimmed, ignoreCase = true)
        }.take(5)

        // Add apps in reverse order so the #1 best match sits directly above the search input pill
        for (app in matchingApps.reversed()) {
            results.add(SearchResult.AppItem(app))
        }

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

    private fun showThemePickerDialog() {
        val dialogBinding = DialogThemePickerBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val isDark = prefs.getBoolean(KEY_THEME, true)
        dialogBinding.ivCheckDark.visibility = if (isDark) View.VISIBLE else View.GONE
        dialogBinding.ivCheckLight.visibility = if (!isDark) View.VISIBLE else View.GONE

        dialogBinding.btnThemeDark.setOnClickListener {
            prefs.edit().putBoolean(KEY_THEME, true).apply()
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            dialog.dismiss()
            clearSearch()
        }

        dialogBinding.btnThemeLight.setOnClickListener {
            prefs.edit().putBoolean(KEY_THEME, false).apply()
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            dialog.dismiss()
            clearSearch()
        }

        dialog.show()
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
        binding.layoutHomePlaceholder.visibility = View.VISIBLE
        hideKeyboard()
        binding.etSearch.clearFocus()
        updatePlaceholderStats()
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
