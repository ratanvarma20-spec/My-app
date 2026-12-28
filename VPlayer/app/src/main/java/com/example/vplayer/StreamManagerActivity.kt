package com.example.vplayer

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class StreamManagerActivity : AppCompatActivity() {
    private lateinit var list: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private var current = emptyList<SavedStream>()
    private val playlistPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val text = runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
        if (text == null) toast("Could not read this playlist") else {
            val count = StreamStore.addM3u(this, text)
            toast("Imported $count stream(s)")
            render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(getColor(R.color.orbit_background))
        }
        root.addView(TextView(this).apply {
            text = "Streams & playlists"; textSize = 24f
            setTextColor(getColor(R.color.orbit_text)); setPadding(0, 0, 0, dp(14))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(Button(this).apply { text = "Add URL"; setOnClickListener { showAddDialog() } }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(Button(this).apply {
            text = "Import M3U"
            setOnClickListener { playlistPicker.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*")) }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(actions)
        list = ListView(this)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Tap to play  •  Long-press to remove"; gravity = Gravity.CENTER
            setTextColor(getColor(R.color.orbit_text_muted)); textSize = 12f; setPadding(0, dp(10), 0, 0)
        })
        setContentView(root)
        list.setOnItemClickListener { _, _, position, _ -> current.getOrNull(position)?.let { PlaybackLauncher.play(this, Uri.parse(it.url)) } }
        list.setOnItemLongClickListener { _, _, position, _ ->
            current.getOrNull(position)?.let {
                AlertDialog.Builder(this).setTitle("Remove stream?").setMessage(it.name)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Remove") { _, _ -> StreamStore.remove(this, it.url); render() }.show()
            }
            true
        }
        render()
    }

    private fun showAddDialog() {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(this).apply { hint = "Stream name (optional)" }
        val url = EditText(this).apply { hint = "https://example.com/live.m3u8"; setSingleLine() }
        container.addView(name); container.addView(url)
        AlertDialog.Builder(this).setTitle("Save a stream").setView(container).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val value = url.text.toString().trim()
                if (value.startsWith("http://", true) || value.startsWith("https://", true) || value.startsWith("rtsp://", true)) {
                    StreamStore.add(this, name.text.toString(), value)
                    render()
                } else toast("Enter a valid HTTP, HTTPS or RTSP URL")
            }.show()
    }

    private fun render() {
        current = StreamStore.all(this)
        adapter.clear()
        adapter.addAll(current.map { "▶  ${it.name}\n     ${it.url}" })
        adapter.notifyDataSetChanged()
    }
    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
