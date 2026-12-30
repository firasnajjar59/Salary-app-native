package com.firasnajjar.salaryapp;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Configuration activity launched when adding (or reconfiguring) a 2x2 Mahberet Material You Tile Widget.
 * Lets the user choose which live metric this tile displays on the home screen.
 */
public class WidgetTileConfigActivity extends AppCompatActivity {
    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    private static final String[] LABELS = new String[] {
        "💰 שכר מצטבר החודש (שכר + שעות עבודה)",
        "📅 המשמרת הבאה (DD, שעות וקו)",
        "🚆 המשמרת היום (סיבובים שבוצעו מתוך סה״כ)",
        "⏱️ הנסיעה הבאה (טיימר ספירה לאחור + RB ומסלול)"
    };

    private static final String[] MODES = new String[] {
        "monthly_salary",
        "next_shift",
        "today_trips",
        "next_trip"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {
            appWidgetId = intent.getExtras().getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            );
        }
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        String currentMode = SalaryStateStore.getTileWidgetMode(this, appWidgetId);
        int checkedIdx = 0;
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(currentMode)) {
                checkedIdx = i;
                break;
            }
        }
        final int[] selected = new int[] { checkedIdx };

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("בחר מה להציג בכרטיס")
            .setSingleChoiceItems(LABELS, checkedIdx, (d, which) -> selected[0] = which)
            .setPositiveButton("שמור והוסף", (d, w) -> {
                String mode = MODES[Math.max(0, Math.min(MODES.length - 1, selected[0]))];
                SalaryStateStore.setTileWidgetMode(this, appWidgetId, mode);
                MahberetTileWidgetProvider.updateSingleWidget(this, appWidgetId);
                Intent res = new Intent();
                res.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                setResult(RESULT_OK, res);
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
            })
            .create();

        dialog.show();
        if (dialog.getWindow() != null && dialog.getWindow().getDecorView() != null) {
            dialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
    }
}
