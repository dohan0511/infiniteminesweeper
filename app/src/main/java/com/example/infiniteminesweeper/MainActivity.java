package com.example.infiniteminesweeper;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * 앱 실행 시 표시되는 메인 화면 액티비티.
 * - 게임 시작, 설정, 게임 방법 안내 화면으로의 이동
 * - SharedPreferences 저장소에서 실제 달성한 최고 기록 로드 및 표시
 */
public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "InfiniteMinesweeperPrefs";
    private static final String KEY_HIGH_SCORE = "high_score";

    private TextView tvHighScore;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        setupClickListeners();
        updateHighScoreDisplay();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 게임 후 메인 화면으로 돌아왔을 때 최고 기록 갱신 반영
        updateHighScoreDisplay();
    }

    private void initViews() {
        tvHighScore = findViewById(R.id.tv_high_score);
    }

    private void setupClickListeners() {
        findViewById(R.id.btn_game_start).setOnClickListener(v -> {
            startActivity(new Intent(this, GameActivity.class));
        });

        findViewById(R.id.btn_settings).setOnClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class));
        });

        findViewById(R.id.btn_how_to_play).setOnClickListener(v -> {
            startActivity(new Intent(this, HowToPlayActivity.class));
        });
    }

    /**
     * SharedPreferences에서 저장된 최고 기록을 불러와 화면에 표시
     */
    private void updateHighScoreDisplay() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int highScore = prefs.getInt(KEY_HIGH_SCORE, 0);
        tvHighScore.setText(getString(R.string.high_score_format, highScore));
    }
}
