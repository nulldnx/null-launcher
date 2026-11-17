package com.nulldnx.launcher.ui

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nulldnx.launcher.data.AppRepository
import com.nulldnx.launcher.databinding.ActivityHiddenAppsBinding
import com.nulldnx.launcher.databinding.DialogEditHiddenAppsBinding
import com.nulldnx.launcher.databinding.ItemAppCheckboxBinding
import com.nulldnx.launcher.databinding.ItemHiddenAppBinding
import com.nulldnx.launcher.model.AppInfo
import java.util.Locale

class HiddenAppsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHiddenAppsBinding
    private lateinit var appRepository: AppRepository
    private val hiddenAppsList = mutableListOf<AppInfo>()
    private lateinit var hiddenAppsAdapter: HiddenAppsGridAdapter

    companion object {
        private const val PREFS_NAME = "null_launcher_prefs"
        private const val KEY_THEME = "pref_theme"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySavedTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityHiddenAppsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        appRepository = AppRepository(this)

        setupUI()
        loadHiddenApps()
    }

    private fun applySavedTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean(KEY_THEME, true)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    private fun setupUI() {
        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnEditHiddenApps.setOnClickListener {
            showEditHiddenAppsDialog()
        }

        hiddenAppsAdapter = HiddenAppsGridAdapter(hiddenAppsList) { app ->
            appRepository.launchApp(this, app)
        }

        binding.rvHiddenApps.layoutManager = GridLayoutManager(this, 3)
        binding.rvHiddenApps.adapter = hiddenAppsAdapter
    }

    private fun loadHiddenApps() {
        hiddenAppsList.clear()
        hiddenAppsList.addAll(appRepository.getHiddenApps())
        hiddenAppsAdapter.notifyDataSetChanged()

        if (hiddenAppsList.isEmpty()) {
            binding.tvEmptyHiddenApps.visibility = View.VISIBLE
            binding.rvHiddenApps.visibility = View.GONE
        } else {
            binding.tvEmptyHiddenApps.visibility = View.GONE
            binding.rvHiddenApps.visibility = View.VISIBLE
        }
    }

    private fun showEditHiddenAppsDialog() {
        val allApps = appRepository.loadAllApps()
        val currentlyHidden = appRepository.getHiddenPackages().toMutableSet()

        val dialogBinding = DialogEditHiddenAppsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val displayedList = allApps.toMutableList()
        val adapter = EditAppsAdapter(displayedList, currentlyHidden)

        dialogBinding.rvAppsToHide.layoutManager = LinearLayoutManager(this)
        dialogBinding.rvAppsToHide.adapter = adapter

        dialogBinding.etFilterApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase(Locale.ROOT) ?: ""
                displayedList.clear()
                if (q.isEmpty()) {
                    displayedList.addAll(allApps)
                } else {
                    displayedList.addAll(allApps.filter { it.label.lowercase(Locale.ROOT).contains(q) })
                }
                adapter.notifyDataSetChanged()
            }
        })

        dialogBinding.btnCancelEditHidden.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnSaveEditHidden.setOnClickListener {
            appRepository.setHiddenPackages(currentlyHidden)
            loadHiddenApps()
            dialog.dismiss()
            Toast.makeText(this, "Aplicaciones actualizadas", Toast.LENGTH_SHORT).show()
        }

        dialog.show()

        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val targetWidth = (screenWidth * 0.90).toInt().coerceAtMost((400 * displayMetrics.density).toInt())
        dialog.window?.setLayout(targetWidth, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    // Grid Adapter for Hidden Apps
    private class HiddenAppsGridAdapter(
        private val list: List<AppInfo>,
        private val onAppClick: (AppInfo) -> Unit
    ) : RecyclerView.Adapter<HiddenAppsGridAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemHiddenAppBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val app = list[position]
            holder.binding.tvHiddenAppName.text = app.label
            holder.binding.ivHiddenAppIcon.setImageDrawable(app.icon)
            holder.itemView.setOnClickListener { onAppClick(app) }
        }

        override fun getItemCount(): Int = list.size

        class ViewHolder(val binding: ItemHiddenAppBinding) : RecyclerView.ViewHolder(binding.root)
    }

    // Adapter for Edit Hidden Apps Dialog with Checkboxes
    private class EditAppsAdapter(
        private val apps: List<AppInfo>,
        private val hiddenSet: MutableSet<String>
    ) : RecyclerView.Adapter<EditAppsAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemAppCheckboxBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val app = apps[position]
            holder.binding.tvCheckboxAppName.text = app.label
            holder.binding.ivCheckboxAppIcon.setImageDrawable(app.icon)

            val isHidden = hiddenSet.contains(app.packageName)
            holder.binding.cbIsHidden.isChecked = isHidden

            fun toggle() {
                if (hiddenSet.contains(app.packageName)) {
                    hiddenSet.remove(app.packageName)
                    holder.binding.cbIsHidden.isChecked = false
                } else {
                    hiddenSet.add(app.packageName)
                    holder.binding.cbIsHidden.isChecked = true
                }
            }

            holder.itemView.setOnClickListener { toggle() }
            holder.binding.cbIsHidden.setOnClickListener { toggle() }
        }

        override fun getItemCount(): Int = apps.size

        class ViewHolder(val binding: ItemAppCheckboxBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
