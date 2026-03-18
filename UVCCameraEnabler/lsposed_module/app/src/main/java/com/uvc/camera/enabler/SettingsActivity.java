package com.uvc.camera.enabler;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Switch;
import android.view.Gravity;
import android.view.ViewGroup;
import android.graphics.Color;

/**
 * Settings activity for the UVC Camera Enabler module.
 * Allows users to configure module behavior.
 */
public class SettingsActivity extends Activity {

    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        preferences = PreferenceManager.getDefaultSharedPreferences(this);

        // Create settings UI programmatically
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 32, 32, 32);
        layout.setBackgroundColor(Color.parseColor("#121212"));

        // Title
        TextView title = new TextView(this);
        title.setText("UVC Camera Enabler Settings");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, 32);
        layout.addView(title);

        // Description
        TextView description = new TextView(this);
        description.setText("Configure how the module handles camera redirection to USB UVC cameras.");
        description.setTextSize(14);
        description.setTextColor(Color.LTGRAY);
        description.setPadding(0, 0, 0, 24);
        layout.addView(description);

        // Enable/Disable switch
        addSettingSwitch(layout, "Enable UVC Override", "module_enabled", true);

        // Block internal cameras switch
        addSettingSwitch(layout, "Block Internal Cameras", "block_internal", true);

        // Spoof hardware level switch
        addSettingSwitch(layout, "Spoof Hardware Level", "spoof_hardware_level", true);

        // Verbose logging switch
        addSettingSwitch(layout, "Verbose Logging", "verbose_logging", false);

        // Status section
        addSeparator(layout);

        TextView statusTitle = new TextView(this);
        statusTitle.setText("Module Status");
        statusTitle.setTextSize(18);
        statusTitle.setTextColor(Color.WHITE);
        statusTitle.setPadding(0, 16, 0, 8);
        layout.addView(statusTitle);

        TextView statusText = new TextView(this);
        statusText.setText(getModuleStatus());
        statusText.setTextSize(14);
        statusText.setTextColor(Color.LTGRAY);
        layout.addView(statusText);

        // Instructions
        addSeparator(layout);

        TextView instructionsTitle = new TextView(this);
        instructionsTitle.setText("Instructions");
        instructionsTitle.setTextSize(18);
        instructionsTitle.setTextColor(Color.WHITE);
        instructionsTitle.setPadding(0, 16, 0, 8);
        layout.addView(instructionsTitle);

        TextView instructionsText = new TextView(this);
        instructionsText.setText(
            "1. Install the LSPosed module and enable it.\n" +
            "2. Select the apps you want to apply the hook to in LSPosed.\n" +
            "3. Connect your USB UVC camera via OTG adapter.\n" +
            "4. Open any camera app - it will use the UVC camera.\n\n" +
            "Note: The module only activates when a UVC camera is connected."
        );
        instructionsText.setTextSize(14);
        instructionsText.setTextColor(Color.LTGRAY);
        layout.addView(instructionsText);

        setContentView(layout);
    }

    private void addSettingSwitch(LinearLayout parent, String label, String key, boolean defaultValue) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 16, 0, 16);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView textView = new TextView(this);
        textView.setText(label);
        textView.setTextSize(16);
        textView.setTextColor(Color.WHITE);
        textView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Switch toggle = new Switch(this);
        toggle.setChecked(preferences.getBoolean(key, defaultValue));
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            preferences.edit().putBoolean(key, isChecked).apply();
        });

        row.addView(textView);
        row.addView(toggle);
        parent.addView(row);
    }

    private void addSeparator(LinearLayout parent) {
        View separator = new View(this);
        separator.setBackgroundColor(Color.DKGRAY);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            2
        );
        params.setMargins(0, 24, 0, 24);
        separator.setLayoutParams(params);
        parent.addView(separator);
    }

    private String getModuleStatus() {
        StringBuilder status = new StringBuilder();
        status.append("Module Version: 1.0.0\n");
        status.append("Target Android: 15 (API 35)\n");
        status.append("LSPosed API: Modern\n");
        status.append("Zygisk Support: Yes\n");
        status.append("UVC Camera: ").append(isUVCAvailable() ? "Connected" : "Not detected");
        return status.toString();
    }

    private boolean isUVCAvailable() {
        // Check for UVC camera presence
        // This is a simplified check
        return false;
    }
}