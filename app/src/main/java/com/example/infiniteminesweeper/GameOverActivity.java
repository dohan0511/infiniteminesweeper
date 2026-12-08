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
 * 지뢰 폭발 시 표시되는 게임 오버 결과 화면 액티비티.
 * - GameActivity로부터 최종 점수 및 공개한 타일 수 데이터를 받아 표시
 * - 최고 기록 달성 시 SharedPreferences 저장소 업데이트
 * - 다시 시작 및 메인 화면 이동 기능 제공
 */
public class GameOverActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "InfiniteMinesweeperPrefs";
    private static final String KEY_HIGH_SCORE = "high_score";

    private TextView tvFinalScore;
    private TextView tvRevealedTiles;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_gameover);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        displayGameResults();
        setupClickListeners();
    }

    private void initViews() {
        tvFinalScore = findViewById(R.id.tv_final_score);
        tvRevealedTiles = findViewById(R.id.tv_revealed_tiles);
    }

    /**
     * GameActivity에서 전달된 최종 점수와 공개한 타일 수를 인텐트로부터 받아와 텍스트로 표시하고 최고 기록을 업데이트
     */
    private void displayGameResults() {
        Intent intent = getIntent();
        if (intent != null) {
            int score = intent.getIntExtra("score", 0);
            int revealedTiles = intent.getIntExtra("revealedTiles", 0);

            tvFinalScore.setText(String.valueOf(score));
            tvRevealedTiles.setText(String.valueOf(revealedTiles));

            saveHighScoreIfBest(score);
        }
    }

    private void saveHighScoreIfBest(int currentScore) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int savedHighScore = prefs.getInt(KEY_HIGH_SCORE, 0);
        if (currentScore > savedHighScore) {
            prefs.edit().putInt(KEY_HIGH_SCORE, currentScore).apply();
        }
    }

    private void setupClickListeners() {
        // 다시 시작 버튼
        findViewById(R.id.btn_restart).setOnClickListener(v -> {
            startActivity(new Intent(this, GameActivity.class));
            finish();
        });

        // 메인 화면 버튼
        findViewById(R.id.btn_main_menu).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
        });
    }
}
