package com.nulldnx.launcher.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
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
import com.nulldnx.launcher.util.DotCommands
import com.nulldnx.launcher.util.MathEvaluator
import com.nulldnx.launcher.util.PowerActionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appRepository: AppRepository
    private lateinit var contactRepository: ContactRepository
    private lateinit var prefs: SharedPreferences
    private lateinit var searchAdapter: SearchAdapter

    private var allVisibleApps: List<AppInfo> = emptyList()

    // Touch gesture tracking for global swipe UP / DOWN and stationary long press
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var isSwipeHandled = false
    private var isLongPressTriggered = false
    private var swipeThreshold = 0f
    private var touchSlop = 0f
    private var longPressSlop = 0f
    private var longPressTimeout = 600L
    private val longPressHandler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null

    companion object {
        private const val PREFS_NAME = "null_launcher_prefs"
        private const val KEY_THEME = "pref_theme"
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            appRepository.invalidateCache()
            loadApps(forceRefresh = true)
        }
    }

    private val requestContactsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                contactRepository.invalidateCache()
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

        swipeThreshold = 40f * resources.displayMetrics.density
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        // Budget touchscreens (like J2 Core) experience minor capacitive jitter of 8-12px.
        // Set slop to 16dp to tolerate resting thumb noise while cancelling quickly on real swipes.
        longPressSlop = maxOf(touchSlop * 1.5f, 16f * resources.displayMetrics.density)
        longPressTimeout = 600L

        appRepository = AppRepository(this)
        contactRepository = ContactRepository(this)

        setupInsets()
        setupRecyclerView()
        setupListeners()
        loadApps()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
    }

    override fun onResume() {
        super.onResume()
        appRepository.invalidateCache()
        loadApps(forceRefresh = true)
        val query = binding.etSearch.text.toString()
        if (query.isNotBlank()) {
            performSearch(query)
        } else {
            binding.etSearch.clearFocus()
            binding.rootLayout.requestFocus()
        }
    }

    override fun onPause() {
        super.onPause()
        longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
        longPressRunnable = null
        hideKeyboard()
        clearSearch()
    }

    /**
     * Global gesture handling:
     * - De abajo para arriba (Swipe UP): Abre el teclado y enfoca el buscador.
     * - De arriba para abajo (Swipe DOWN): Oculta el teclado y quita el foco.
     * - Long press estacionario (sin movimiento): Bloquea y apaga la pantalla.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = ev.rawX
                touchDownY = ev.rawY
                isSwipeHandled = false
                isLongPressTriggered = false

                // Schedule long-press screen lock only if on clean home (no active search query or results)
                if (binding.etSearch.text.isNullOrEmpty() && binding.rvSearchResults.visibility != View.VISIBLE) {
                    longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
                    val runnable = Runnable {
                        if (!isSwipeHandled && !isLongPressTriggered) {
                            isLongPressTriggered = true
                            hideKeyboard()
                            binding.etSearch.clearFocus()
                            PowerActionHelper.lockScreen(this)
                        }
                    }
                    longPressRunnable = runnable
                    longPressHandler.postDelayed(runnable, longPressTimeout)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaX = ev.rawX - touchDownX
                val deltaY = ev.rawY - touchDownY
                val absX = abs(deltaX)
                val absY = abs(deltaY)

                // Only cancel long-press if movement exceeds the jitter-tolerant slop threshold!
                if (absX > longPressSlop || absY > longPressSlop) {
                    longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
                    longPressRunnable = null
                }

                if (!isSwipeHandled && !isLongPressTriggered) {
                    // Vertical gesture threshold for swipe UP / DOWN
                    if (absY > swipeThreshold && absY > absX * 1.2f) {
                        // Immediately cancel long-press when a swipe begins
                        longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
                        longPressRunnable = null

                        if (deltaY < 0) {
                            // De abajo hacia arriba (Swipe UP) -> Mostrar teclado
                            openKeyboardAndFocusSearch()
                            isSwipeHandled = true
                            return true
                        } else {
                            // De arriba hacia abajo (Swipe DOWN) -> Ocultar teclado
                            hideKeyboard()
                            binding.etSearch.clearFocus()
                            isSwipeHandled = true
                            return true
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                longPressRunnable?.let { longPressHandler.removeCallbacks(it) }
                longPressRunnable = null

                if (isLongPressTriggered) {
                    return true
                }
                if (isSwipeHandled) {
                    return true
                }
            }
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
                hideKeyboard()
                clearSearch()
                appRepository.launchApp(this, app)
            },
            onContactClicked = { contact ->
                hideKeyboard()
                showContactActionsDialog(contact)
            },
            onWhatsAppClicked = { intlNumber ->
                hideKeyboard()
                clearSearch()
                ClickToChatHelper.openWhatsApp(this, intlNumber)
            },
            onTelegramClicked = { intlNumber ->
                hideKeyboard()
                clearSearch()
                ClickToChatHelper.openTelegram(this, intlNumber)
            },
            onCallClicked = { intlNumber ->
                hideKeyboard()
                clearSearch()
                ClickToChatHelper.openDialer(this, intlNumber)
            },
            onSmsClicked = { intlNumber ->
                hideKeyboard()
                clearSearch()
                ClickToChatHelper.openSms(this, intlNumber)
            },
            onCalculatorClicked = { result ->
                copyToClipboard("Result", result)
                binding.etSearch.setText(result)
                binding.etSearch.setSelection(result.length)
            },
            onWebSearchClicked = { query ->
                hideKeyboard()
                clearSearch()
                openWebSearch(query)
            },
            onChipClicked = { chipId ->
                hideKeyboard()
                clearSearch()
                when (chipId) {
                    "hidden_apps" -> {
                        startActivity(Intent(this, HiddenAppsActivity::class.java))
                    }
                    "theme_settings" -> {
                        showThemePickerDialog()
                    }
                    "power_menu" -> {
                        PowerActionHelper.openPowerMenu(this)
                    }
                }
            }
        )

        val layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvSearchResults.layoutManager = layoutManager
        binding.rvSearchResults.adapter = searchAdapter
        binding.rvSearchResults.setHasFixedSize(true)
        binding.rvSearchResults.itemAnimator = null
        binding.rvSearchResults.setItemViewCacheSize(10)
    }

    private fun setupListeners() {
        binding.viewDismiss.setOnClickListener {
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

        binding.etSearch.setOnEditorActionListener { _, _, _ ->
            val q = binding.etSearch.text?.toString() ?: ""
            if (DotCommands.isTheme(q)) {
                hideKeyboard()
                showThemePickerDialog()
                true
            } else if (DotCommands.isHidden(q)) {
                hideKeyboard()
                clearSearch()
                startActivity(Intent(this, HiddenAppsActivity::class.java))
                true
            } else if (DotCommands.isPower(q)) {
                hideKeyboard()
                clearSearch()
                PowerActionHelper.openPowerMenu(this)
                true
            } else {
                val bestApp = searchAdapter.currentList.filterIsInstance<SearchResult.AppItem>().lastOrNull()
                if (bestApp != null) {
                    hideKeyboard()
                    clearSearch()
                    appRepository.launchApp(this, bestApp.app)
                    true
                } else {
                    false
                }
            }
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

    private fun loadApps(forceRefresh: Boolean = false) {
        lifecycleScope.launch(Dispatchers.IO) {
            val apps = appRepository.getVisibleApps(forceRefresh)
            if (contactRepository.hasPermission()) {
                contactRepository.searchContacts("", limit = 1)
            }
            withContext(Dispatchers.Main) {
                allVisibleApps = apps
                val query = binding.etSearch.text.toString()
                if (query.isNotBlank()) {
                    performSearch(query)
                }
            }
        }
    }

    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(systemBars.bottom, ime.bottom)
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomInset)
            if (ime.bottom > 0 && searchAdapter.itemCount > 0) {
                binding.rvSearchResults.post {
                    val last = searchAdapter.itemCount - 1
                    if (last >= 0) binding.rvSearchResults.scrollToPosition(last)
                }
            }
            insets
        }
    }

    private fun submitSearchResults(results: List<SearchResult>) {
        searchAdapter.submitList(results)
        if (results.isNotEmpty()) {
            binding.rvSearchResults.post {
                val last = results.lastIndex
                if (last >= 0) binding.rvSearchResults.scrollToPosition(last)
            }
        }
    }

    /**
     * Bottom-to-Top Results Stacking:
     * In a RecyclerView with stackFromEnd = true:
     * - Position 0 appears at the TOP of the screen.
     * - Position results.size - 1 appears at the BOTTOM of the screen (closest to the search pill).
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
        val results = mutableListOf<SearchResult>()

        // 1. Special Action Chips (Triggered exclusively via dot-commands .theme, .hidden, and .power)
        if (DotCommands.isTheme(trimmed)) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "theme_settings",
                    label = getString(R.string.chip_theme),
                    iconRes = R.drawable.ic_theme
                )
            )
            searchAdapter.submitList(results)
            return
        }

        if (DotCommands.isHidden(trimmed)) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "hidden_apps",
                    label = getString(R.string.chip_hidden_apps),
                    iconRes = R.drawable.ic_lock
                )
            )
            searchAdapter.submitList(results)
            return
        }

        if (DotCommands.isPower(trimmed)) {
            results.add(
                SearchResult.ChipActionItem(
                    id = "power_menu",
                    label = getString(R.string.chip_power),
                    iconRes = R.drawable.ic_power
                )
            )
            searchAdapter.submitList(results)
            return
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

        // 4. Contacts (One above another, located above the apps; only from 3+ chars, max 2)
        if (trimmed.length >= 3 && !trimmed.all { it.isDigit() }) {
            if (contactRepository.hasPermission()) {
                val contacts = contactRepository.searchContacts(trimmed, limit = 2)
                // Add in reverse so the best match is closer to the apps/thumb
                for (c in contacts.reversed()) {
                    results.add(SearchResult.ContactItem(c))
                }
            } else if (!hasAskedContactsPermission) {
                hasAskedContactsPermission = true
                requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }

        // 5. Apps (Ranked by relevance: prefix match -> word prefix -> substring if len >= 2; #1 sits closest to bottom input)
        val hiddenPackages = appRepository.getHiddenPackages()
        val matchingApps = rankAndFilterApps(trimmed, hiddenPackages)

        // Add apps in reverse order so the #1 best match sits directly above the search input pill
        for (app in matchingApps.reversed()) {
            results.add(SearchResult.AppItem(app))
        }

        submitSearchResults(results)
    }

    /**
     * Ranks visible apps matching [query]:
     * 0 = app label starts with query
     * 1 = a word inside app label starts with query
     * 2 = app label contains query anywhere (only when query.length >= 2)
     */
    private fun rankAndFilterApps(query: String, hiddenPackages: Set<String>): List<AppInfo> {
        val wordDelimiters = charArrayOf(' ', '-', '_', '.', '+')
        return allVisibleApps
            .asSequence()
            .filter { !it.isHidden && !hiddenPackages.contains(it.packageName) }
            .mapNotNull { app ->
                val label = app.label
                val score = when {
                    label.startsWith(query, ignoreCase = true) -> 0
                    label.split(*wordDelimiters).any { word ->
                        word.isNotEmpty() && word.startsWith(query, ignoreCase = true)
                    } -> 1
                    query.length >= 2 && label.contains(query, ignoreCase = true) -> 2
                    else -> null
                }
                score?.let { app to it }
            }
            .sortedWith(compareBy({ it.second }, { it.first.label.lowercase() }))
            .map { it.first }
            .take(3)
            .toList()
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

        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val targetWidth = (screenWidth * 0.85).toInt().coerceAtMost((360 * displayMetrics.density).toInt())
        dialog.window?.setLayout(targetWidth, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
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

        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val targetWidth = (screenWidth * 0.85).toInt().coerceAtMost((360 * displayMetrics.density).toInt())
        dialog.window?.setLayout(targetWidth, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun openWebSearch(query: String) {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Could not open browser", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(this, "Copied: $text", Toast.LENGTH_SHORT).show()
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
        val view = currentFocus ?: binding.etSearch
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
        binding.etSearch.clearFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (binding.etSearch.text.isNotBlank()) {
            clearSearch()
        } else {
            // Stay on home
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: Exception) {}
    }
}
