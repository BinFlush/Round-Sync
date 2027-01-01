package ca.pkay.rcloneexplorer.Settings

import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import ca.pkay.rcloneexplorer.Activities.SharingActivity
import ca.pkay.rcloneexplorer.BuildConfig
import ca.pkay.rcloneexplorer.Log2File
import ca.pkay.rcloneexplorer.R
import ca.pkay.rcloneexplorer.util.ActivityHelper
import ca.pkay.rcloneexplorer.util.FLog
import de.felixnuesse.extract.extensions.tag
import de.felixnuesse.extract.settings.preferences.ButtonPreference
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.regex.Pattern


class LogPreferencesFragment : PreferenceFragmentCompat() {

    private lateinit var sharedPreferences: SharedPreferences

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings_logging_preferences, rootKey)
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        requireActivity().title = getString(R.string.logging_settings_header)

        findPreference<Preference>("TempKeyShareLog")?.setOnPreferenceClickListener {
            shareLogFile()
            true
        }

        findPreference<Preference>("TempKeyDeleteLog")?.setOnPreferenceClickListener {
            deleteLogFile()
            true
        }

        val sigkill = findPreference<Preference>("TempKeySigquit") as ButtonPreference
        sigkill.setButtonText(getString(R.string.pref_send_sigquit_button))
        sigkill.setButtonOnClick {
            sigquitAll()
        }

    }


    /**
     * The log file lies in the app's own storage, which other apps cannot
     * read, a file manager among them. This hands it to an app that the user
     * chooses, with a permission to read this one file.
     */
    private fun shareLogFile() {
        val context = requireContext()
        val logFile = Log2File.logFile(context)
        if (logFile.length() == 0L) {
            Toast.makeText(context, R.string.pref_share_log_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileprovider", logFile)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The permission that the intent carries applies to the addresses in
        // its clip.
        send.clipData = ClipData.newRawUri("", uri)
        val chooser = Intent.createChooser(send, null)
        // The app's own sharing screen is not offered: it takes files of
        // other apps only.
        chooser.putExtra(
            Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(context, SharingActivity::class.java))
        )
        ActivityHelper.tryStartActivity(context, chooser)
    }

    /**
     * In the app's own storage the log file cannot be deleted with a file
     * manager, so the settings offer it.
     */
    private fun deleteLogFile() {
        val context = requireContext()
        val logFile = Log2File.logFile(context)
        val text = if (logFile.exists() && logFile.delete()) {
            R.string.pref_delete_log_done
        } else {
            R.string.pref_share_log_empty
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private fun sigquitAll() {
        Toast.makeText(context, "Square Sync: Stopping everything", Toast.LENGTH_LONG).show()
        try {
            val runtime = Runtime.getRuntime()
            val process = runtime.exec("ps")
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            var line: String?
            val output = StringBuilder()
            while ((reader.readLine().also { line = it }) != null) {
                output.append('\n')
                output.append(line)
            }

            process.waitFor()

            val regex = "\\s+(\\d+)\\s+\\d+\\s+\\d+\\s+.+librclone.+$"
            val pattern = Pattern.compile(regex, Pattern.MULTILINE)
            val matcher = pattern.matcher(output.toString())

            while (matcher.find()) {
                for (i in 1..matcher.groupCount()) {
                    val pidMatch = matcher.group(i) ?: continue
                    val pid = pidMatch.toInt()
                    FLog.i(tag(), "SIGQUIT to process pid=%s", pid)
                    Process.sendSignal(pid, Process.SIGNAL_QUIT)
                }
            }
            Process.killProcess(Process.myPid())
        } catch (e: IOException) {
            FLog.e(tag(), "Error executing shell commands", e)
        } catch (e: InterruptedException) {
            FLog.e(tag(), "Error executing shell commands", e)
        }
    }
}