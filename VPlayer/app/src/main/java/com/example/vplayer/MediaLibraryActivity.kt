package com.example.vplayer

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

private data class LibraryEntry(val uri: Uri, val title: String, val durationMs: Long, val isVideo: Boolean, val dateAdded: Long)

class MediaLibraryActivity : AppCompatActivity() {
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var filterSpinner: Spinner
    private lateinit var sortSpinner: Spinner
    private val entries = mutableListOf<LibraryEntry>()
    private val visibleEntries = mutableListOf<LibraryEntry>()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { loadLibrary() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        ensurePermission()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(getColor(R.color.orbit_background))
        }
        root.addView(TextView(this).apply {
            text = "Your library"; textSize = 25f; setTextColor(getColor(R.color.orbit_text))
            setPadding(0, 0, 0, dp(12))
        })
        search = EditText(this).apply {
            hint = "Search videos and music"; setSingleLine()
            setTextColor(getColor(R.color.orbit_text)); setHintTextColor(getColor(R.color.orbit_text_muted))
            setPadding(dp(14), 0, dp(14), 0); background = getDrawable(R.drawable.bg_input)
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(50)))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        filterSpinner = Spinner(this)
        filterSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("All media", "Videos", "Audio", "Favourites"))
        controls.addView(filterSpinner, LinearLayout.LayoutParams(0, dp(48), 1f))
        sortSpinner = Spinner(this)
        sortSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Newest", "Name A–Z", "Longest"))
        controls.addView(sortSpinner, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(controls)
        list = ListView(this).apply { divider = ColorDrawable(getColor(R.color.orbit_border)); dividerHeight = dp(1); setBackgroundColor(getColor(R.color.orbit_background)) }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Tap to play  •  Long-press to favourite"; textSize = 12f
            setTextColor(getColor(R.color.orbit_text_muted)); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        setContentView(root)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = render()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        filterSpinner.onItemSelectedListener = SimpleSelectionListener { render() }
        sortSpinner.onItemSelectedListener = SimpleSelectionListener { render() }
        list.setOnItemClickListener { _, _, position, _ ->
            visibleEntries.getOrNull(position)?.let { PlaybackLauncher.play(this, it.uri) }
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            visibleEntries.getOrNull(position)?.let {
                val added = FavoriteStore.toggle(this, it.uri.toString())
                Toast.makeText(this, if (added) "Added to favourites" else "Removed from favourites", Toast.LENGTH_SHORT).show()
                render()
            }
            true
        }
    }

    private fun ensurePermission() {
        val permissions = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        } else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        val missing = permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) loadLibrary() else permissionLauncher.launch(missing.toTypedArray())
    }

    private fun loadLibrary() {
        entries.clear()
        val hasVideo = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        val hasAudio = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasVideo) query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
        if (hasAudio) query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false)
        render()
    }

    private fun query(collection: Uri, isVideo: Boolean) {
        val durationColumn = if (isVideo) MediaStore.Video.VideoColumns.DURATION else MediaStore.Audio.AudioColumns.DURATION
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED, durationColumn)
        try {
            contentResolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val durationColIndex = cursor.getColumnIndexOrThrow(durationColumn)
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                    entries += LibraryEntry(uri, cursor.getString(nameCol) ?: "Untitled", cursor.getLong(durationColIndex), isVideo, cursor.getLong(dateCol))
                }
            }
        } catch (_: SecurityException) {
            // Permission denial leaves the library empty but the app remains usable.
        }
    }

    private fun render() {
        if (!::list.isInitialized) return
        val query = search.text.toString().trim().lowercase(Locale.ROOT)
        val favourites = FavoriteStore.all(this)
        val filtered = entries.filter { entry ->
            val kindMatch = when (filterSpinner.selectedItemPosition) {
                1 -> entry.isVideo
                2 -> !entry.isVideo
                3 -> favourites.contains(entry.uri.toString())
                else -> true
            }
            kindMatch && (query.isEmpty() || entry.title.lowercase(Locale.ROOT).contains(query))
        }
        val sorted = when (sortSpinner.selectedItemPosition) {
            1 -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            2 -> filtered.sortedByDescending { it.durationMs }
            else -> filtered.sortedByDescending { it.dateAdded }
        }
        visibleEntries.clear()
        visibleEntries.addAll(sorted)
        adapter.clear()
        adapter.addAll(sorted.map {
            val star = if (favourites.contains(it.uri.toString())) "★" else " "
            val kind = if (it.isVideo) "VIDEO" else "AUDIO"
            "$star  $kind  •  ${it.title}\n     ${formatDuration(it.durationMs)}"
        })
        adapter.notifyDataSetChanged()
    }

    private fun formatDuration(ms: Long): String {
        val seconds = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
