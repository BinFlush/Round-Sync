package ca.pkay.rcloneexplorer;

import androidx.core.content.FileProvider;

/**
 * Hands single files of the app to another app, with a permission for that
 * one file: a file of a remote that the other app is asked to show, and the
 * log file. Which folders it can hand out from is written in
 * file_provider_paths.xml.
 *
 * Android's reference page for FileProvider asks for a class of the app's
 * own here, instead of naming FileProvider itself in the manifest.
 */
public class AppFileProvider extends FileProvider {

    public AppFileProvider() {
        super(R.xml.file_provider_paths);
    }
}
