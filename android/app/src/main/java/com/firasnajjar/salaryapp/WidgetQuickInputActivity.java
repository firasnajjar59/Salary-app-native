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

import org.json.JSONObject;

/**
 * Ultra-light translucent dialog Activity launched ONLY when tapping "🚆 רכבת / RB"
 * from the home screen widget or notification. Floats right above the home screen
 * in an isolated task (taskAffinity="") so it NEVER opens or brings MainActivity forward.
 */
public class WidgetQuickInputActivity extends AppCompatActivity {
    public static final String EXTRA_CURRENT_TRAIN = "widget_current_train";
    public static final String EXTRA_CURRENT_RB = "widget_current_rb";
    public static final String EXTRA_TRIP_LABEL = "widget_trip_label";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        final String shiftId = intent != null ? intent.getStringExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID) : "";
        final String tripId = intent != null ? intent.getStringExtra(SalaryNotificationHelper.EXTRA_TRIP_ID) : "";
        final String currentTrain = intent != null ? intent.getStringExtra(EXTRA_CURRENT_TRAIN) : "";
        final String currentRb = intent != null ? intent.getStringExtra(EXTRA_CURRENT_RB) : "";
        final String tripLabel = intent != null ? intent.getStringExtra(EXTRA_TRIP_LABEL) : "";

        float dp = getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int padH = Math.round(20 * dp);
        int padV = Math.round(10 * dp);
        container.setPadding(padH, padV, padH, Math.round(4 * dp));

        if (tripLabel != null && !tripLabel.trim().isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(tripLabel.trim());
            sub.setTextSize(13f);
            sub.setAlpha(0.75f);
            sub.setPadding(0, 0, 0, Math.round(10 * dp));
            container.addView(sub);
        }

        // Field 1: Train Number
        TextView trainLbl = new TextView(this);
        trainLbl.setText("מספר רכבת");
        trainLbl.setTextSize(12.5f);
        trainLbl.setAlpha(0.85f);
        container.addView(trainLbl);

        final EditText trainInput = new EditText(this);
        trainInput.setHint("למשל 2045");
        trainInput.setSingleLine(true);
        trainInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_NORMAL);
        trainInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        trainInput.setGravity(Gravity.CENTER_HORIZONTAL);
        trainInput.setTextSize(18f);
        if (currentTrain != null && !currentTrain.trim().isEmpty()) {
            trainInput.setText(currentTrain.trim());
            trainInput.setSelection(trainInput.getText().length());
        }
        container.addView(trainInput);

        // Field 2: RB Number
        TextView rbLbl = new TextView(this);
        rbLbl.setText("מספר RB");
        rbLbl.setTextSize(12.5f);
        rbLbl.setAlpha(0.85f);
        rbLbl.setPadding(0, Math.round(10 * dp), 0, 0);
        container.addView(rbLbl);

        final EditText rbInput = new EditText(this);
        rbInput.setHint("למשל RB142 או 142");
        rbInput.setSingleLine(true);
        rbInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        rbInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        rbInput.setGravity(Gravity.CENTER_HORIZONTAL);
        rbInput.setTextSize(17f);
        if (currentRb != null && !currentRb.trim().isEmpty()) {
            rbInput.setText(currentRb.trim());
            rbInput.setSelection(rbInput.getText().length());
        }
        container.addView(rbInput);

        final Runnable saveAndFinish = () -> {
            String trainVal = trainInput.getText() != null ? trainInput.getText().toString().trim() : "";
            String rbVal = rbInput.getText() != null ? rbInput.getText().toString().trim() : "";
            try {
                JSONObject payload = new JSONObject();
                payload.put("trainNumber", trainVal);
                payload.put("rb", rbVal);
                SalaryStateStore.applyBackgroundAction(this, "bg-set-trip-meta", shiftId, tripId, payload.toString());
            } catch (Exception ignored) {}
            finish();
            overridePendingTransition(0, 0);
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle("🚆 מספר רכבת ו־RB")
            .setView(container)
            .setPositiveButton("שמור", (d, w) -> saveAndFinish.run())
            .setNegativeButton("ביטול", (d, w) -> {
                finish();
                overridePendingTransition(0, 0);
            })
            .setOnCancelListener(d -> {
                finish();
                overridePendingTransition(0, 0);
            });

        if ((currentTrain != null && !currentTrain.trim().isEmpty()) || (currentRb != null && !currentRb.trim().isEmpty())) {
            builder.setNeutralButton("נקה", (d, w) -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("trainNumber", "");
                    payload.put("rb", "");
                    SalaryStateStore.applyBackgroundAction(this, "bg-set-trip-meta", shiftId, tripId, payload.toString());
                } catch (Exception ignored) {}
                finish();
                overridePendingTransition(0, 0);
            });
        }

        final AlertDialog dialog = builder.create();
        rbInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                dialog.dismiss();
                saveAndFinish.run();
                return true;
            }
            return false;
        });

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialog.show();
        trainInput.requestFocus();
    }
}
