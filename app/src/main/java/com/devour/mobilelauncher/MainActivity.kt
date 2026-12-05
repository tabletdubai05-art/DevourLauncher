package com.devour.mobilelauncher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.documentfile.provider.DocumentFile
import com.devour.mobilelauncher.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedGameFolderUri: Uri? = null

    private val prefs by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val requestLegacyStoragePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val selectFolderLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            persistUriPermission(uri)
            selectedGameFolderUri = uri
            prefs.edit().putString(KEY_SAVED_FOLDER_URI, uri.toString()).apply()
            validateGameDirectory(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        enableImmersiveMode()
        setupListeners()
        restoreSavedFolder()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, binding.root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun setupListeners() {
        binding.btnSelectFolder.setOnClickListener {
            ensureStoragePermissionsIfNeeded()
            selectFolderLauncher.launch(selectedGameFolderUri)
        }

        binding.btnLaunchGame.setOnClickListener {
            val folderUri = selectedGameFolderUri ?: return@setOnClickListener
            if (validateGameDirectory(folderUri)) {
                launchGame(folderUri)
            } else {
                Toast.makeText(this, "Arquivos do jogo não encontrados.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun restoreSavedFolder() {
        val savedUriString = prefs.getString(KEY_SAVED_FOLDER_URI, null) ?: return
        val savedUri = Uri.parse(savedUriString)
        selectedGameFolderUri = savedUri
        validateGameDirectory(savedUri)
    }

    private fun persistUriPermission(uri: Uri) {
        val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(uri, takeFlags)
        } catch (_: SecurityException) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
        }
    }

    private fun validateGameDirectory(treeUri: Uri): Boolean {
        val rootDir = DocumentFile.fromTreeUri(this, treeUri)
        if (rootDir == null || !rootDir.exists() || !rootDir.isDirectory) {
            updateUiState(treeUri.lastPathSegment ?: "Pasta inválida", "Não foi possível acessar a pasta.", false)
            return false
        }

        val exeFile = rootDir.findFile(REQUIRED_EXE)
        val dataDir = rootDir.findFile(REQUIRED_DATA_DIR)
        val hasExe = exeFile != null && exeFile.exists() && exeFile.isFile
        val hasDataDir = dataDir != null && dataDir.exists() && dataDir.isDirectory
        val displayPath = rootDir.name ?: treeUri.lastPathSegment ?: treeUri.toString()

        return if (hasExe && hasDataDir) {
            updateUiState(displayPath, "Arquivos validados: DEVOUR.exe e DEVOUR_Data encontrados.", true)
            true
        } else {
            updateUiState(displayPath, "Arquivos ausentes: verifique se DEVOUR.exe e DEVOUR_Data estão na pasta.", false)
            false
        }
    }

    private fun updateUiState(pathText: String, statusText: String, isValid: Boolean) {
        binding.tvSelectedPath.text = pathText
        binding.tvValidationStatus.text = statusText
        binding.tvValidationStatus.setTextColor(
            if (isValid) Color.parseColor("#66BB6A") else Color.parseColor("#EF5350")
        )
        binding.btnLaunchGame.isEnabled = isValid
        binding.btnLaunchGame.alpha = if (isValid) 1.0f else 0.45f
    }

    private fun ensureStoragePermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else {
            val perms = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            if (perms.isNotEmpty()) {
                requestLegacyStoragePermissionLauncher.launch(perms.toTypedArray())
            }
        }
    }

    private fun launchGame(folderUri: Uri) {
        Toast.makeText(this, "Iniciando DEVOUR...", Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val PREFS_NAME = "devour_launcher_prefs"
        private const val KEY_SAVED_FOLDER_URI = "saved_game_folder_uri"
        private const val REQUIRED_EXE = "DEVOUR.exe"
        private const val REQUIRED_DATA_DIR = "DEVOUR_Data"
    }
}
