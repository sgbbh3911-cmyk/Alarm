package com.example.chargealarm

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var player: SoundPlayer
    private val fileLabels = HashMap<String, TextView>()
    private var pendingKind: String? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("alarm", Context.MODE_PRIVATE)
        player = SoundPlayer(this)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        root.addView(TextView(this).apply { text = "🔌 Alarm Cas HP"; textSize = 24f })
        root.addView(TextView(this).apply {
            text = "HP berbunyi saat charger dicolok atau dicabut, bahkan saat layar mati."
            setPadding(0, dp(6), 0, dp(12))
        })

        val toggle = Button(this)
        fun refresh() {
            toggle.text = if (prefs.getBoolean("enabled", false)) "Matikan alarm" else "Aktifkan alarm"
        }
        toggle.setOnClickListener {
            val on = !prefs.getBoolean("enabled", false)
            prefs.edit().putBoolean("enabled", on).apply()
            val i = Intent(this, AlarmService::class.java)
            if (on) startForegroundService(i) else stopService(i)
            refresh()
        }
        refresh()
        root.addView(toggle)

        root.addView(section("plug", "Saat dicolok", "Charger terpasang"))
        root.addView(section("unplug", "Saat dicabut", "Charger dicabut"))

        root.addView(CheckBox(this).apply {
            text = "Getar"
            isChecked = prefs.getBoolean("vibrate", true)
            setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("vibrate", c).apply() }
        })
        root.addView(TextView(this).apply {
            text = "Tips: agar tidak dimatikan sistem, buka Pengaturan HP → Aplikasi → Alarm Cas → Baterai → pilih \"Tanpa batasan\"."
            setPadding(0, dp(12), 0, 0)
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun section(kind: String, title: String, defText: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(18), 0, 0)
        }
        box.addView(TextView(this).apply { text = title; textSize = 18f })

        val modes = listOf("beep", "text", "file")
        val spin = Spinner(this)
        spin.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Nada bawaan", "Teks (dibacakan)", "File musik")
        )

        val edit = EditText(this).apply {
            hint = "Kalimat yang dibacakan"
            setText(prefs.getString("${kind}_text", defText))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    prefs.edit().putString("${kind}_text", s?.toString() ?: "").apply()
                }
            })
        }
        val pick = Button(this).apply {
            text = "Pilih file musik"
            setOnClickListener {
                pendingKind = kind
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "audio/*"
                        addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        )
                    }, 42
                )
            }
        }
        val label = TextView(this).apply { text = prefs.getString("${kind}_name", "Belum ada file") }
        fileLabels[kind] = label

        fun show() {
            val m = spin.selectedItemPosition
            edit.visibility = if (m == 1) View.VISIBLE else View.GONE
            pick.visibility = if (m == 2) View.VISIBLE else View.GONE
            label.visibility = if (m == 2) View.VISIBLE else View.GONE
        }
        spin.setSelection(modes.indexOf(prefs.getString("${kind}_mode", "beep")).coerceAtLeast(0))
        spin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                prefs.edit().putString("${kind}_mode", modes[pos]).apply()
                show()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        val test = Button(this).apply {
            text = "▶ Coba suara"
            setOnClickListener { player.play(kind) }
        }

        box.addView(spin)
        box.addView(edit)
        box.addView(pick)
        box.addView(label)
        box.addView(test)
        show()
        return box
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val kind = pendingKind ?: return
        val uri = data?.data ?: return
        if (req == 42 && res == RESULT_OK) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            var name = uri.lastPathSegment ?: "file"
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && i >= 0) name = c.getString(i)
            }
            prefs.edit().putString("${kind}_uri", uri.toString()).putString("${kind}_name", name).apply()
            fileLabels[kind]?.text = name
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
