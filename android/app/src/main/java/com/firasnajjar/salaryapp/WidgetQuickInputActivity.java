package com.firasnajjar.salaryapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Ultra-light translucent dialog Activity launched ONLY when tapping "🚆 מס׳ רכבת"
 * from the home screen widget or notification. Floats right above the home screen
 * in an isolated task (taskAffinity="") so it NEVER opens or brings MainActivity forward.
 */
public class WidgetQuickInputActivity extends AppCompatActivity {
    public static final String EXTRA_CURRENT_TRAIN = "widget_current_train";
    public static final String EXTRA_TRIP_LABEL = "widget_trip_label";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        final String shiftId = intent != null ? intent.getStringExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID) : "";
        final String tripId = intent != null ? intent.getStringExtra(SalaryNotificationHelper.EXTRA_TRIP_ID) : "";
        final String currentTrain = intent != null ? intent.getStringExtra(EXTRA_CURRENT_TRAIN) : "";
        final String tripLabel = intent != null ? intent.getStringExtra(EXTRA_TRIP_LABEL) : "";

        float dp = getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int padH = Math.round(20 * dp);
        int padV = Math.round(12 * dp);
        container.setPadding(padH, padV, padH, Math.round(4 * dp));

        if (tripLabel != null && !tripLabel.trim().isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(tripLabel.trim());
            sub.setTextSize(13f);
            sub.setAlpha(0.75f);
            sub.setPadding(0, 0, 0, Math.round(10 * dp));
            container.addView(sub);
        }

        final EditText input = new EditText(this);
        input.setHint("הזן מספר רכבת (למשל 2045)");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_NORMAL);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setGravity(Gravity.CENTER_HORIZONTAL);
        input.setTextSize(18f);
        if (currentTrain != null && !currentTrain.trim().isEmpty()) {
            input.setText(currentTrain.trim());
            input.setSelection(input.getText().length());
        }
        container.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle("🚆 מספר רכבת")
            .setView(container)
            .setPositiveButton("שמור", (d, w) -> {
                String val = input.getText() != null ? input.getText().toString().trim() : "";
                SalaryStateStore.applyBackgroundAction(this, "bg-set-train", shiftId, tripId, val);
                finish();
                overridePendingTransition(0, 0);
            })
            .setNegativeButton("ביטול", (d, w) -> {
                finish();
                overridePendingTransition(0, 0);
            })
            .setOnCancelListener(d -> {
                finish();
                overridePendingTransition(0, 0);
            });

        if (currentTrain != null && !currentTrain.trim().isEmpty()) {
            builder.setNeutralButton("נקה", (d, w) -> {
                SalaryStateStore.applyBackgroundAction(this, "bg-set-train", shiftId, tripId, "");
                finish();
                overridePendingTransition(0, 0);
            });
        }

        final AlertDialog dialog = builder.create();
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                String val = input.getText() != null ? input.getText().toString().trim() : "";
                SalaryStateStore.applyBackgroundAction(this, "bg-set-train", shiftId, tripId, val);
                dialog.dismiss();
                finish();
                overridePendingTransition(0, 0);
                return true;
            }
            return false;
        });

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialog.show();
        input.requestFocus();
    }
}
