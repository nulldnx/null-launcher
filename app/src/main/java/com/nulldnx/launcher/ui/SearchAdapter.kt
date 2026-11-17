package com.nulldnx.launcher.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.nulldnx.launcher.R
import com.nulldnx.launcher.databinding.ItemAppBinding
import com.nulldnx.launcher.databinding.ItemCalculatorBinding
import com.nulldnx.launcher.databinding.ItemChipActionBinding
import com.nulldnx.launcher.databinding.ItemClickToChatBinding
import com.nulldnx.launcher.databinding.ItemContactBinding
import com.nulldnx.launcher.databinding.ItemSearchSuggestionBinding
import com.nulldnx.launcher.model.AppInfo
import com.nulldnx.launcher.model.ContactInfo
import com.nulldnx.launcher.model.SearchResult

class SearchAdapter(
    private val onAppClicked: (AppInfo) -> Unit,
    private val onContactClicked: (ContactInfo) -> Unit,
    private val onWhatsAppClicked: (String) -> Unit,
    private val onTelegramClicked: (String) -> Unit,
    private val onCallClicked: (String) -> Unit,
    private val onSmsClicked: (String) -> Unit,
    private val onCalculatorClicked: (String) -> Unit,
    private val onWebSearchClicked: (String) -> Unit,
    private val onChipClicked: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_APP = 1
        private const val TYPE_CONTACT = 2
        private const val TYPE_CLICK_TO_CHAT = 3
        private const val TYPE_CALCULATOR = 4
        private const val TYPE_WEB_SEARCH = 5
        private const val TYPE_CHIP = 6
    }

    private var items: List<SearchResult> = emptyList()

    val currentList: List<SearchResult>
        get() = items

    fun submitList(newItems: List<SearchResult>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is SearchResult.AppItem -> TYPE_APP
            is SearchResult.ContactItem -> TYPE_CONTACT
            is SearchResult.ClickToChatCard -> TYPE_CLICK_TO_CHAT
            is SearchResult.CalculatorItem -> TYPE_CALCULATOR
            is SearchResult.WebSearchItem -> TYPE_WEB_SEARCH
            is SearchResult.ChipActionItem -> TYPE_CHIP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_APP -> AppViewHolder(ItemAppBinding.inflate(inflater, parent, false))
            TYPE_CONTACT -> ContactViewHolder(ItemContactBinding.inflate(inflater, parent, false))
            TYPE_CLICK_TO_CHAT -> ClickToChatViewHolder(ItemClickToChatBinding.inflate(inflater, parent, false))
            TYPE_CALCULATOR -> CalculatorViewHolder(ItemCalculatorBinding.inflate(inflater, parent, false))
            TYPE_WEB_SEARCH -> WebSearchViewHolder(ItemSearchSuggestionBinding.inflate(inflater, parent, false))
            TYPE_CHIP -> ChipViewHolder(ItemChipActionBinding.inflate(inflater, parent, false))
            else -> throw IllegalArgumentException("Unknown viewType: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is SearchResult.AppItem -> (holder as AppViewHolder).bind(item.app)
            is SearchResult.ContactItem -> (holder as ContactViewHolder).bind(item.contact)
            is SearchResult.ClickToChatCard -> (holder as ClickToChatViewHolder).bind(item)
            is SearchResult.CalculatorItem -> (holder as CalculatorViewHolder).bind(item)
            is SearchResult.WebSearchItem -> (holder as WebSearchViewHolder).bind(item)
            is SearchResult.ChipActionItem -> (holder as ChipViewHolder).bind(item)
        }
    }

    override fun getItemCount(): Int = items.size

    inner class AppViewHolder(private val binding: ItemAppBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(app: AppInfo) {
            binding.tvAppName.text = app.label
            binding.ivAppIcon.setImageDrawable(app.icon)
            binding.root.setOnClickListener { onAppClicked(app) }
        }
    }

    inner class ContactViewHolder(private val binding: ItemContactBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(contact: ContactInfo) {
            binding.tvContactName.text = contact.name
            binding.tvContactPhone.text = contact.phoneNumber
            binding.root.setOnClickListener { onContactClicked(contact) }
        }
    }

    inner class ClickToChatViewHolder(private val binding: ItemClickToChatBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(card: SearchResult.ClickToChatCard) {
            binding.tvCountryHeader.text = card.countryLabel.uppercase()
            binding.tvFormattedNumber.text = card.formattedNumber

            binding.btnActionWhatsapp.setOnClickListener { onWhatsAppClicked(card.internationalNumber) }
            binding.btnActionTelegram.setOnClickListener { onTelegramClicked(card.internationalNumber) }
            binding.btnActionCall.setOnClickListener { onCallClicked(card.internationalNumber) }
            binding.btnActionSms.setOnClickListener { onSmsClicked(card.internationalNumber) }
        }
    }

    inner class CalculatorViewHolder(private val binding: ItemCalculatorBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(calc: SearchResult.CalculatorItem) {
            binding.tvCalcFormula.text = "${calc.formula} ="
            binding.tvCalcResult.text = calc.result
            binding.root.setOnClickListener { onCalculatorClicked(calc.result) }
        }
    }

    inner class WebSearchViewHolder(private val binding: ItemSearchSuggestionBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(web: SearchResult.WebSearchItem) {
            binding.tvSuggestionText.text = "${itemView.context.getString(R.string.search_web_prefix)} \"${web.query}\""
            binding.root.setOnClickListener { onWebSearchClicked(web.query) }
        }
    }

    inner class ChipViewHolder(private val binding: ItemChipActionBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(chip: SearchResult.ChipActionItem) {
            binding.tvChipLabel.text = chip.label
            binding.ivChipIcon.setImageDrawable(ContextCompat.getDrawable(itemView.context, chip.iconRes))
            binding.root.setOnClickListener { onChipClicked(chip.id) }
        }
    }
}
