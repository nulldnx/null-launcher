package com.nulldnx.launcher.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object ClickToChatHelper {

    private val VZLA_PREFIXES = listOf("0412", "0414", "0424", "0416", "0426")
    private val VZLA_SHORT_PREFIXES = listOf("412", "414", "424", "416", "426")

    data class ParsedPhone(
        val internationalDigits: String,
        val formattedDisplay: String,
        val country: String
    )

    fun isPossiblePhoneNumber(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        // Must contain at least 4 digits
        val digitsCount = trimmed.count { it.isDigit() }
        if (digitsCount < 4) return false

        // Should not contain letters
        if (trimmed.any { it.isLetter() }) return false

        // Should only contain valid phone characters: +, digits, spaces, -, (, )
        return trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }
    }

    fun parsePhoneNumber(input: String): ParsedPhone {
        val trimmed = input.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }

        // 1. Venezuelan format with leading zero: 0412 123 4567 (11 digits)
        for (p in VZLA_PREFIXES) {
            if (digits.startsWith(p) && digits.length >= 10) {
                val sub = digits.substring(1) // remove leading 0
                val intl = "58$sub"
                val formatted = if (sub.length == 10) {
                    "+58 ${sub.substring(0, 3)} ${sub.substring(3, 6)} ${sub.substring(6)}"
                } else {
                    "+58 $sub"
                }
                return ParsedPhone(
                    internationalDigits = intl,
                    formattedDisplay = formatted,
                    country = "VENEZUELA"
                )
            }
        }

        // 2. Venezuelan format with 58: 58412 123 4567 (12 digits)
        if (digits.startsWith("58") && digits.length >= 12) {
            val rest = digits.substring(2)
            val formatted = if (rest.length == 10) {
                "+58 ${rest.substring(0, 3)} ${rest.substring(3, 6)} ${rest.substring(6)}"
            } else {
                "+58 $rest"
            }
            return ParsedPhone(
                internationalDigits = digits,
                formattedDisplay = formatted,
                country = "VENEZUELA"
            )
        }

        // 3. Venezuelan format without 0: 412 123 4567 (10 digits)
        for (p in VZLA_SHORT_PREFIXES) {
            if (digits.startsWith(p) && digits.length == 10) {
                val intl = "58$digits"
                val formatted = "+58 ${digits.substring(0, 3)} ${digits.substring(3, 6)} ${digits.substring(6)}"
                return ParsedPhone(
                    internationalDigits = intl,
                    formattedDisplay = formatted,
                    country = "VENEZUELA"
                )
            }
        }

        // 4. International number with '+'
        if (hasPlus) {
            return ParsedPhone(
                internationalDigits = digits,
                formattedDisplay = "+$digits",
                country = "INTERNACIONAL"
            )
        }

        // 5. Default fallback
        val formatted = if (digits.length >= 10) "+$digits" else digits
        return ParsedPhone(
            internationalDigits = digits,
            formattedDisplay = formatted,
            country = "DIRECTO"
        )
    }

    fun openWhatsApp(context: Context, internationalDigits: String) {
        val clean = internationalDigits.trimStart('+')
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$clean")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                // Fallback to WhatsApp Business or browser chooser
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: Exception) {
                Toast.makeText(context, "No se pudo abrir WhatsApp", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openTelegram(context: Context, internationalDigits: String) {
        val clean = internationalDigits.trimStart('+')
        val uri = Uri.parse("https://t.me/+$clean")

        val telegramPackages = listOf(
            "org.thunderdog.challegram", // Telegram X
            "org.telegram.messenger",   // Telegram Oficial
            "org.telegram.messenger.web",
            "org.telegram.plus"
        )

        // Target installed Telegram client directly (Telegram X / Telegram)
        for (pkg in telegramPackages) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                try {
                    context.startActivity(intent)
                    return
                } catch (_: Exception) {}
            }
        }

        try {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo abrir Telegram", Toast.LENGTH_SHORT).show()
        }
    }

    fun openDialer(context: Context, phoneNumber: String) {
        val uri = Uri.parse("tel:${Uri.encode(phoneNumber)}")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo abrir el marcador", Toast.LENGTH_SHORT).show()
        }
    }

    fun openSms(context: Context, phoneNumber: String) {
        val uri = Uri.parse("smsto:${Uri.encode(phoneNumber)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo abrir la app de mensajes", Toast.LENGTH_SHORT).show()
        }
    }
}
