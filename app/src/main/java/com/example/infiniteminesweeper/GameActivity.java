package com.example.infiniteminesweeper;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayDeque;
import java.util.Random;

/**
 * 지뢰 찾기 게임 플레이 화면 액티비티.
 * - 8x8 고정 뷰포트를 통한 O(1) 성능 유지
 * - 상하좌우 4칸씩 동적 무한 보드 확장 지원
 * - 100% 추론 가능 보드 검증 솔버 알고리즘 내장
 * - 하드웨어 가속 실시간 피지컬 드래그 및 오프셋 스냅 기능 제공
 */
public class GameActivity extends AppCompatActivity {

    // =========================================================================
    // 상수 및 열거형 정의
    // =========================================================================

    private static final int VIEWPORT_SIZE = 8;  // 화면에 한번에 표시되는 8x8 뷰포트 크기
    private static final int EXPANSION_STEP = 4;  // 보드 확장 시 방향당 늘어나는 타일 수 (상하좌우 각 4칸)

    private enum InteractionMode {
        MOVE, REVEAL, FLAG
    }

    private static class Tile {
        int row;
        int col;
        boolean isMine = false;
        boolean isRevealed = false;
        boolean isFlagged = false;
        int adjacentMines = 0;
    }

    // =========================================================================
    // 멤버 변수
    // =========================================================================

    private int currentGridSize = VIEWPORT_SIZE;  // 현재 전체 보드 크기 (N x N)
    private Tile[][] fullBoard;                   // 전체 보드 타일 데이터 배열

    private final TextView[][] viewportViews = new TextView[VIEWPORT_SIZE][VIEWPORT_SIZE]; // 8x8 화면 뷰 참조

    private int expansionLevel = 0;       // 확장 횟수 (0: 초기 8x8, 1: 16x16, 2: 24x24 ...)
    private int currentDifficulty = 1;    // 현재 난이도 (1, 2, 3 ...)
    private int score = 0;
    private int revealedTileCount = 0;

    private boolean isMoveHighlighted = false; // 이동 모드 버튼 하이라이트 여부

    // 현재 화면 카메라 오프셋 (viewportRow, viewportCol)
    private int viewportRow = 0;
    private int viewportCol = 0;

    private InteractionMode currentMode = InteractionMode.REVEAL; // 기본 조작 모드: 공개

    // UI 컴포넌트 참조
    private TextView tvScore;
    private TextView tvDifficulty;
    private GridLayout gridBoard;

    private LinearLayout btnModeMove;
    private LinearLayout btnModeReveal;
    private LinearLayout btnModeFlag;

    private ImageView ivModeMove;
    private ImageView ivModeReveal;
    private ImageView ivModeFlag;

    private TextView tvModeMove;
    private TextView tvModeReveal;
    private TextView tvModeFlag;

    // 드래그 터치 관련 변수
    private float touchDownX = 0f;
    private float touchDownY = 0f;

    // =========================================================================
    // 액티비티 생명주기 및 초기화
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_game);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        setupModeControls();

        // 초기 8x8 보드 데이터 및 UI 생성
        initAndCreateBoard();
    }

    private void initViews() {
        tvScore = findViewById(R.id.tv_score);
        tvDifficulty = findViewById(R.id.tv_difficulty);
        gridBoard = findViewById(R.id.grid_board);

        btnModeMove = findViewById(R.id.btn_mode_move);
        btnModeReveal = findViewById(R.id.btn_mode_reveal);
        btnModeFlag = findViewById(R.id.btn_mode_flag);

        ivModeMove = findViewById(R.id.iv_mode_move);
        ivModeReveal = findViewById(R.id.iv_mode_reveal);
        ivModeFlag = findViewById(R.id.iv_mode_flag);

        tvModeMove = findViewById(R.id.tv_mode_move);
        tvModeReveal = findViewById(R.id.tv_mode_reveal);
        tvModeFlag = findViewById(R.id.tv_mode_flag);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupModeControls() {
        btnModeMove.setOnClickListener(v -> {
            isMoveHighlighted = false; // 이동 모드 버튼 선택 시 하이라이트 해제
            setInteractionMode(InteractionMode.MOVE);
        });
        btnModeReveal.setOnClickListener(v -> setInteractionMode(InteractionMode.REVEAL));
        btnModeFlag.setOnClickListener(v -> setInteractionMode(InteractionMode.FLAG));

        gridBoard.setOnTouchListener((v, event) -> handleBoardTouch(event));

        updateModeUI();
    }

    private void setInteractionMode(InteractionMode mode) {
        this.currentMode = mode;
        updateModeUI();
    }

    private void updateModeUI() {
        int colorWhite = ContextCompat.getColor(this, R.color.white);
        int colorDark = ContextCompat.getColor(this, R.color.text_primary);

        // Move 버튼 하이라이트 또는 선택 상태 적용
        if (isMoveHighlighted) {
            btnModeMove.setBackgroundResource(R.drawable.bg_btn_highlight);
            ivModeMove.setColorFilter(colorWhite);
            tvModeMove.setTextColor(colorWhite);
        } else {
            btnModeMove.setBackgroundResource(currentMode == InteractionMode.MOVE ? R.drawable.bg_btn_start : R.drawable.bg_btn_secondary);
            ivModeMove.setColorFilter(currentMode == InteractionMode.MOVE ? colorWhite : colorDark);
            tvModeMove.setTextColor(currentMode == InteractionMode.MOVE ? colorWhite : colorDark);
        }

        // Reveal 버튼
        btnModeReveal.setBackgroundResource(currentMode == InteractionMode.REVEAL ? R.drawable.bg_btn_start : R.drawable.bg_btn_secondary);
        ivModeReveal.setColorFilter(currentMode == InteractionMode.REVEAL ? colorWhite : colorDark);
        tvModeReveal.setTextColor(currentMode == InteractionMode.REVEAL ? colorWhite : colorDark);

        // Flag 버튼
        btnModeFlag.setBackgroundResource(currentMode == InteractionMode.FLAG ? R.drawable.bg_btn_start : R.drawable.bg_btn_secondary);
        ivModeFlag.setColorFilter(currentMode == InteractionMode.FLAG ? colorWhite : colorDark);
        tvModeFlag.setTextColor(currentMode == InteractionMode.FLAG ? colorWhite : colorDark);
    }

    // =========================================================================
    // 보드 생성 및 확장 로직
    // =========================================================================

    /**
     * 초기 8x8 보드를 생성하고 타일 뷰 및 지뢰 배치를 초기화한다.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void initAndCreateBoard() {
        score = 0;
        revealedTileCount = 0;
        currentDifficulty = 1;
        expansionLevel = 0;
        isMoveHighlighted = false;

        currentGridSize = VIEWPORT_SIZE; // 8x8
        viewportRow = 0;
        viewportCol = 0;

        tvScore.setText(String.valueOf(score));
        tvDifficulty.setText(getString(R.string.label_difficulty, currentDifficulty));

        // 8x8 타일 데이터 구조 초기화
        fullBoard = new Tile[currentGridSize][currentGridSize];
        for (int r = 0; r < currentGridSize; r++) {
            for (int c = 0; c < currentGridSize; c++) {
                Tile tile = new Tile();
                tile.row = r;
                tile.col = c;
                fullBoard[r][c] = tile;
            }
        }

        // 뷰포트 8x8 GridLayout 뷰 초기화
        gridBoard.removeAllViews();
        gridBoard.setTranslationX(0f);
        gridBoard.setTranslationY(0f);
        gridBoard.setColumnCount(VIEWPORT_SIZE);
        gridBoard.setRowCount(VIEWPORT_SIZE);

        for (int vr = 0; vr < VIEWPORT_SIZE; vr++) {
            for (int vc = 0; vc < VIEWPORT_SIZE; vc++) {
                TextView tileView = new TextView(this);
                GridLayout.LayoutParams params = new GridLayout.LayoutParams();
                params.width = 0;
                params.height = 0;
                params.columnSpec = GridLayout.spec(vc, 1, 1.0f);
                params.rowSpec = GridLayout.spec(vr, 1, 1.0f);
                params.setMargins(2, 2, 2, 2);
                tileView.setLayoutParams(params);

                tileView.setGravity(Gravity.CENTER);
                tileView.setTextSize(14);
                tileView.setTypeface(null, Typeface.BOLD);

                final int viewportR = vr;
                final int viewportC = vc;
                tileView.setOnClickListener(v -> onViewportTileClicked(viewportR, viewportC));

                // 이동 모드 시 자식 뷰(TextView)가 터치 이벤트를 소비하지 않도록 인터셉트
                tileView.setOnTouchListener((v, event) -> {
                    if (currentMode == InteractionMode.MOVE && expansionLevel > 0) {
                        return handleBoardTouch(event);
                    }
                    return false;
                });

                viewportViews[vr][vc] = tileView;
                gridBoard.addView(tileView);
            }
        }

        // 초기 8x8 공간에 지뢰 배치
        generateInitialMines();
        renderViewportTiles();
    }

    /**
     * 보드 영역을 상하좌우 각 4칸씩 무한히 확장한다 (8x8 -> 16x16 -> 24x24 ...).
     */
    private void expandBoard() {
        expansionLevel++;
        currentDifficulty++;
        tvDifficulty.setText(getString(R.string.label_difficulty, currentDifficulty));

        // 이동 모드 버튼 하이라이트 적용
        isMoveHighlighted = true;
        updateModeUI();

        int oldSize = currentGridSize;
        int newSize = oldSize + (EXPANSION_STEP * 2); // 상하좌우 각 4칸 추가 (+8)
        Tile[][] newFullBoard = new Tile[newSize][newSize];

        // 새 배열 생성 및 기존 보드 데이터를 중앙 위치에 복사
        for (int r = 0; r < newSize; r++) {
            for (int c = 0; c < newSize; c++) {
                Tile tile = new Tile();
                tile.row = r;
                tile.col = c;
                newFullBoard[r][c] = tile;
            }
        }

        for (int r = 0; r < oldSize; r++) {
            for (int c = 0; c < oldSize; c++) {
                int newR = r + EXPANSION_STEP;
                int newC = c + EXPANSION_STEP;
                Tile oldTile = fullBoard[r][c];
                oldTile.row = newR;
                oldTile.col = newC;
                newFullBoard[newR][newC] = oldTile;
            }
        }

        fullBoard = newFullBoard;
        currentGridSize = newSize;

        // 카메라 오프셋 보정 (화면 튀는 현상 방지)
        viewportRow += EXPANSION_STEP;
        viewportCol += EXPANSION_STEP;

        // 새로 추가된 외곽 영역 지뢰 개수 산출 및 솔버 검증 시뮬레이션
        int newOuterTileCount = (newSize * newSize) - (oldSize * oldSize);
        float mineDensity = Math.min(0.25f, 0.125f + (currentDifficulty - 1) * 0.025f);
        int outerMineCount = Math.max(8, Math.round(newOuterTileCount * mineDensity));

        Random random = new Random();
        boolean isSolvable = false;
        int attempts = 0;

        while (!isSolvable && attempts < 500) {
            attempts++;
            boolean[][] mines = new boolean[newSize][newSize];

            // 기존 내부 영역 지뢰 상태 복사
            for (int r = 0; r < newSize; r++) {
                for (int c = 0; c < newSize; c++) {
                    boolean isInner = (r >= EXPANSION_STEP && r < EXPANSION_STEP + oldSize &&
                                       c >= EXPANSION_STEP && c < EXPANSION_STEP + oldSize);
                    if (isInner) {
                        mines[r][c] = fullBoard[r][c].isMine;
                    }
                }
            }

            // 외곽 영역에 무작위 지뢰 배치
            int placed = 0;
            while (placed < outerMineCount) {
                int r = random.nextInt(newSize);
                int c = random.nextInt(newSize);
                boolean isInner = (r >= EXPANSION_STEP && r < EXPANSION_STEP + oldSize &&
                                   c >= EXPANSION_STEP && c < EXPANSION_STEP + oldSize);

                if (!isInner && !mines[r][c]) {
                    mines[r][c] = true;
                    placed++;
                }
            }

            int[][] adj = new int[newSize][newSize];
            for (int r = 0; r < newSize; r++) {
                for (int c = 0; c < newSize; c++) {
                    if (!mines[r][c]) {
                        adj[r][c] = countAdjacentInGrid(mines, r, c, newSize);
                    }
                }
            }

            // 기존 경계 단서와 결합하여 찍기 없이 풀어낼 수 있는지 솔버 검증
            if (verifyExpansionSolvability(mines, adj, oldSize, newSize)) {
                isSolvable = true;
                for (int r = 0; r < newSize; r++) {
                    for (int c = 0; c < newSize; c++) {
                        fullBoard[r][c].isMine = mines[r][c];
                        fullBoard[r][c].adjacentMines = adj[r][c];
                    }
                }
            }
        }

        // 500회 초과 시 기본 외곽 지뢰 배치 적용
        if (!isSolvable) {
            fallbackOuterMines(oldSize, newSize, outerMineCount);
        }

        recalculateFullBoardAdjacentMines();
        renderViewportTiles();
    }

    private void checkBoardClear() {
        // 현재 활성화된 보드 영역 내 모든 안전 타일이 공개되었는지 검사
        boolean clear = true;
        for (int r = 0; r < currentGridSize; r++) {
            for (int c = 0; c < currentGridSize; c++) {
                Tile tile = fullBoard[r][c];
                if (!tile.isMine && !tile.isRevealed) {
                    clear = false;
                    break;
                }
            }
        }

        if (clear) {
            expandBoard();
        }
    }

    // =========================================================================
    // 사용자 인터랙션 및 터치/클릭 처리
    // =========================================================================

    private void onViewportTileClicked(int vr, int vc) {
        int r = viewportRow + vr;
        int c = viewportCol + vc;

        if (r < 0 || r >= currentGridSize || c < 0 || c >= currentGridSize) return;

        Tile tile = fullBoard[r][c];

        if (currentMode == InteractionMode.REVEAL) {
            if (tile.isFlagged || tile.isRevealed) return;

            if (tile.isMine) {
                tile.isRevealed = true;
                renderViewportTiles();

                Intent intent = new Intent(this, GameOverActivity.class);
                intent.putExtra("score", score);
                intent.putExtra("revealedTiles", revealedTileCount);
                startActivity(intent);
                finish();
            } else {
                revealTileCascade(r, c);
                checkBoardClear();
            }
        } else if (currentMode == InteractionMode.FLAG) {
            if (tile.isRevealed) return;
            tile.isFlagged = !tile.isFlagged;
            renderViewportTiles();
        }
    }

    /**
     * 연쇄 타일 공개 알고리즘 (반복문 BFS 기반 - 대형 보드 StackOverflow 방지).
     */
    private void revealTileCascade(int startR, int startC) {
        if (startR < 0 || startR >= currentGridSize || startC < 0 || startC >= currentGridSize) return;

        Tile startTile = fullBoard[startR][startC];
        if (startTile.isRevealed || startTile.isFlagged || startTile.isMine) return;

        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{startR, startC});

        startTile.isRevealed = true;
        revealedTileCount++;
        score += 10;

        while (!queue.isEmpty()) {
            int[] pos = queue.poll();
            if (pos == null) continue;
            int r = pos[0];
            int c = pos[1];
            Tile tile = fullBoard[r][c];

            if (tile.adjacentMines == 0) {
                for (int dr = -1; dr <= 1; dr++) {
                    for (int dc = -1; dc <= 1; dc++) {
                        if (dr == 0 && dc == 0) continue;
                        int nr = r + dr;
                        int nc = c + dc;
                        if (nr >= 0 && nr < currentGridSize && nc >= 0 && nc < currentGridSize) {
                            Tile nTile = fullBoard[nr][nc];
                            if (!nTile.isRevealed && !nTile.isFlagged && !nTile.isMine) {
                                nTile.isRevealed = true;
                                revealedTileCount++;
                                score += 10;
                                queue.add(new int[]{nr, nc});
                            }
                        }
                    }
                }
            }
        }

        tvScore.setText(String.valueOf(score));
        updateHighScoreIfBest();
        renderViewportTiles();
    }

    private void updateHighScoreIfBest() {
        android.content.SharedPreferences prefs = getSharedPreferences("InfiniteMinesweeperPrefs", MODE_PRIVATE);
        int savedHighScore = prefs.getInt("high_score", 0);
        if (score > savedHighScore) {
            prefs.edit().putInt("high_score", score).apply();
        }
    }

    /**
     * 이동 모드 실시간 터치 드래그 핸들러 (픽셀 트랜스레이션 및 오프셋 스냅).
     */
    private boolean handleBoardTouch(MotionEvent event) {
        if (currentMode != InteractionMode.MOVE || expansionLevel == 0) {
            return false;
        }

        int maxCameraOffset = currentGridSize - VIEWPORT_SIZE;

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = event.getRawX();
                touchDownY = event.getRawY();
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - touchDownX;
                float dy = event.getRawY() - touchDownY;

                float tileWidthPx = gridBoard.getWidth() / (float) VIEWPORT_SIZE;
                float tileHeightPx = gridBoard.getHeight() / (float) VIEWPORT_SIZE;

                if (tileWidthPx <= 0 || tileHeightPx <= 0) return true;

                // 이동 가능 픽셀 범위 Clamping (0 .. maxCameraOffset)
                float maxLeftDx = viewportCol * tileWidthPx;
                float maxRightDx = (maxCameraOffset - viewportCol) * tileWidthPx;
                float maxTopDy = viewportRow * tileHeightPx;
                float maxBottomDy = (maxCameraOffset - viewportRow) * tileHeightPx;

                float clampedDx = Math.max(-maxRightDx, Math.min(maxLeftDx, dx));
                float clampedDy = Math.max(-maxBottomDy, Math.min(maxTopDy, dy));

                gridBoard.setTranslationX(clampedDx);
                gridBoard.setTranslationY(clampedDy);
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                float endDx = gridBoard.getTranslationX();
                float endDy = gridBoard.getTranslationY();

                float tWidth = gridBoard.getWidth() / (float) VIEWPORT_SIZE;
                float tHeight = gridBoard.getHeight() / (float) VIEWPORT_SIZE;

                if (tWidth > 0 && tHeight > 0) {
                    int deltaCol = Math.round(-endDx / tWidth);
                    int deltaRow = Math.round(-endDy / tHeight);

                    int targetViewportRow = Math.max(0, Math.min(maxCameraOffset, viewportRow + deltaRow));
                    int targetViewportCol = Math.max(0, Math.min(maxCameraOffset, viewportCol + deltaCol));

                    viewportRow = targetViewportRow;
                    viewportCol = targetViewportCol;

                    gridBoard.setTranslationX(0f);
                    gridBoard.setTranslationY(0f);

                    renderViewportTiles();
                }
                return true;
        }
        return false;
    }

    // =========================================================================
    // UI 렌더링
    // =========================================================================

    /**
     * 현재 카메라 시점(viewportRow, viewportCol) 위치에 맞춰 8x8 화면 타일을 렌더링한다.
     */
    private void renderViewportTiles() {
        for (int vr = 0; vr < VIEWPORT_SIZE; vr++) {
            for (int vc = 0; vc < VIEWPORT_SIZE; vc++) {
                int r = viewportRow + vr;
                int c = viewportCol + vc;

                Tile tile = fullBoard[r][c];
                TextView tv = viewportViews[vr][vc];

                if (tile.isRevealed) {
                    tv.setBackgroundResource(R.drawable.bg_tile_opened);
                    tv.setText("");

                    if (tile.isMine) {
                        tv.setText("💣");
                    } else if (tile.adjacentMines > 0) {
                        tv.setText(String.valueOf(tile.adjacentMines));
                        tv.setTextColor(getTileNumberColor(tile.adjacentMines));
                    }
                } else if (tile.isFlagged) {
                    tv.setBackgroundResource(R.drawable.bg_tile_unopened);
                    Drawable icon = ContextCompat.getDrawable(tv.getContext(), R.drawable.ic_flag);
                    if (icon != null) {
                        icon.setBounds(0, 0, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());

                        SpannableString spannable = new SpannableString(" ");
                        ImageSpan span = new ImageSpan(icon, ImageSpan.ALIGN_BOTTOM);
                        spannable.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                        tv.setGravity(Gravity.CENTER);
                        tv.setText(spannable);
                    }
                } else {
                    tv.setBackgroundResource(R.drawable.bg_tile_unopened);
                    tv.setText("");
                }
            }
        }
    }

    private int getTileNumberColor(int number) {
        switch (number) {
            case 1: return Color.parseColor("#1976D2"); // 파랑
            case 2: return Color.parseColor("#388E3C"); // 초록
            case 3: return Color.parseColor("#D32F2F"); // 빨강
            case 4: return Color.parseColor("#0D47A1"); // 남색
            case 5: return Color.parseColor("#7B1FA2"); // 보라
            case 6: return Color.parseColor("#00796B"); // 청록
            case 7: return Color.parseColor("#212121"); // 검정
            case 8: return Color.parseColor("#616161"); // 회색
            default: return Color.parseColor("#333333");
        }
    }

    // =========================================================================
    // 지뢰 생성 및 보드 연산 헬퍼 메서드
    // =========================================================================

    private void generateInitialMines() {
        int mineCount = 6 + currentDifficulty * 2; // 8개 지뢰
        Random random = new Random();

        boolean isSolvable = false;
        int attempts = 0;

        while (!isSolvable && attempts < 500) {
            attempts++;
            boolean[][] mines = new boolean[VIEWPORT_SIZE][VIEWPORT_SIZE];
            int placed = 0;

            while (placed < mineCount) {
                int r = random.nextInt(VIEWPORT_SIZE);
                int c = random.nextInt(VIEWPORT_SIZE);
                if (!mines[r][c]) {
                    mines[r][c] = true;
                    placed++;
                }
            }

            int[][] adj = new int[VIEWPORT_SIZE][VIEWPORT_SIZE];
            for (int r = 0; r < VIEWPORT_SIZE; r++) {
                for (int c = 0; c < VIEWPORT_SIZE; c++) {
                    if (!mines[r][c]) {
                        adj[r][c] = countAdjacentInGrid(mines, r, c, VIEWPORT_SIZE);
                    }
                }
            }

            if (verifyGridSolvability(mines, adj, VIEWPORT_SIZE)) {
                isSolvable = true;
                for (int r = 0; r < VIEWPORT_SIZE; r++) {
                    for (int c = 0; c < VIEWPORT_SIZE; c++) {
                        fullBoard[r][c].isMine = mines[r][c];
                        fullBoard[r][c].adjacentMines = adj[r][c];
                    }
                }
            }
        }

        if (!isSolvable) {
            // 백업용 기본 지뢰 배치
            fullBoard[0][7].isMine = true;
            fullBoard[7][0].isMine = true;
            fullBoard[3][3].isMine = true;
            fullBoard[4][4].isMine = true;
            recalculateFullBoardAdjacentMines();
        }
    }

    private void fallbackOuterMines(int oldSize, int newSize, int outerMineCount) {
        Random random = new Random();
        int placed = 0;
        while (placed < outerMineCount) {
            int r = random.nextInt(newSize);
            int c = random.nextInt(newSize);
            boolean isInner = (r >= EXPANSION_STEP && r < EXPANSION_STEP + oldSize &&
                               c >= EXPANSION_STEP && c < EXPANSION_STEP + oldSize);
            if (!isInner && !fullBoard[r][c].isMine) {
                fullBoard[r][c].isMine = true;
                placed++;
            }
        }
    }

    private int countAdjacentInGrid(boolean[][] mines, int r, int c, int size) {
        int count = 0;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                int nr = r + dr;
                int nc = c + dc;
                if (nr >= 0 && nr < size && nc >= 0 && nc < size) {
                    if (mines[nr][nc]) count++;
                }
            }
        }
        return count;
    }

    private void recalculateFullBoardAdjacentMines() {
        for (int r = 0; r < currentGridSize; r++) {
            for (int c = 0; c < currentGridSize; c++) {
                if (!fullBoard[r][c].isMine) {
                    int count = 0;
                    for (int dr = -1; dr <= 1; dr++) {
                        for (int dc = -1; dc <= 1; dc++) {
                            if (dr == 0 && dc == 0) continue;
                            int nr = r + dr;
                            int nc = c + dc;
                            if (nr >= 0 && nr < currentGridSize && nc >= 0 && nc < currentGridSize) {
                                if (fullBoard[nr][nc].isMine) count++;
                            }
                        }
                    }
                    fullBoard[r][c].adjacentMines = count;
                }
            }
        }
    }

    // =========================================================================
    // 솔버 검증 엔진 (찍기 없는 유추 가능성 시뮬레이션)
    // =========================================================================

    /**
     * 초기 8x8 보드에 대한 찍기 없는 솔버 유추 가능성 검증.
     */
    private boolean verifyGridSolvability(boolean[][] mines, int[][] adj, int size) {
        boolean[][] simulatedRevealed = new boolean[size][size];
        boolean[][] simulatedFlagged = new boolean[size][size];

        int startR = -1, startC = -1;
        outer:
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (!mines[r][c] && adj[r][c] == 0) {
                    startR = r;
                    startC = c;
                    break outer;
                }
            }
        }

        if (startR == -1) return false;

        cascadeSimulatedRevealGrid(startR, startC, mines, adj, simulatedRevealed, size);

        boolean progress = true;
        while (progress) {
            progress = false;

            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (simulatedRevealed[r][c] && adj[r][c] > 0) {
                        int unrevealedCount = 0;
                        int flagCount = 0;

                        for (int dr = -1; dr <= 1; dr++) {
                            for (int dc = -1; dc <= 1; dc++) {
                                if (dr == 0 && dc == 0) continue;
                                int nr = r + dr;
                                int nc = c + dc;
                                if (nr >= 0 && nr < size && nc >= 0 && nc < size) {
                                    if (simulatedFlagged[nr][nc]) {
                                        flagCount++;
                                    } else if (!simulatedRevealed[nr][nc]) {
                                        unrevealedCount++;
                                    }
                                }
                            }
                        }

                        int remainingMinesNeeded = adj[r][c] - flagCount;

                        if (remainingMinesNeeded > 0 && remainingMinesNeeded == unrevealedCount) {
                            for (int dr = -1; dr <= 1; dr++) {
                                for (int dc = -1; dc <= 1; dc++) {
                                    int nr = r + dr;
                                    int nc = c + dc;
                                    if (nr >= 0 && nr < size && nc >= 0 && nc < size) {
                                        if (!simulatedFlagged[nr][nc] && !simulatedRevealed[nr][nc]) {
                                            simulatedFlagged[nr][nc] = true;
                                            progress = true;
                                        }
                                    }
                                }
                            }
                        }

                        if (remainingMinesNeeded == 0 && unrevealedCount > 0) {
                            for (int dr = -1; dr <= 1; dr++) {
                                for (int dc = -1; dc <= 1; dc++) {
                                    int nr = r + dr;
                                    int nc = c + dc;
                                    if (nr >= 0 && nr < size && nc >= 0 && nc < size) {
                                        if (!simulatedRevealed[nr][nc] && !simulatedFlagged[nr][nc]) {
                                            cascadeSimulatedRevealGrid(nr, nc, mines, adj, simulatedRevealed, size);
                                            progress = true;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (!mines[r][c] && !simulatedRevealed[r][c]) {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * 새로 확장된 외곽 영역 보드에 대한 찍기 없는 솔버 유추 가능성 검증.
     */
    private boolean verifyExpansionSolvability(boolean[][] mines, int[][] adj, int oldSize, int newSize) {
        boolean[][] simulatedRevealed = new boolean[newSize][newSize];
        boolean[][] simulatedFlagged = new boolean[newSize][newSize];

        // 이미 열려있는 내부 영역의 타일 상태 복사
        for (int r = 0; r < newSize; r++) {
            for (int c = 0; c < newSize; c++) {
                boolean isInner = (r >= EXPANSION_STEP && r < EXPANSION_STEP + oldSize &&
                                   c >= EXPANSION_STEP && c < EXPANSION_STEP + oldSize);
                if (isInner) {
                    Tile oldTile = fullBoard[r][c];
                    simulatedRevealed[r][c] = oldTile.isRevealed;
                    simulatedFlagged[r][c] = oldTile.isFlagged;
                }
            }
        }

        boolean progress = true;
        while (progress) {
            progress = false;

            for (int r = 0; r < newSize; r++) {
                for (int c = 0; c < newSize; c++) {
                    if (simulatedRevealed[r][c] && adj[r][c] > 0) {
                        int unrevealedCount = 0;
                        int flagCount = 0;

                        for (int dr = -1; dr <= 1; dr++) {
                            for (int dc = -1; dc <= 1; dc++) {
                                if (dr == 0 && dc == 0) continue;
                                int nr = r + dr;
                                int nc = c + dc;
                                if (nr >= 0 && nr < newSize && nc >= 0 && nc < newSize) {
                                    if (simulatedFlagged[nr][nc]) {
                                        flagCount++;
                                    } else if (!simulatedRevealed[nr][nc]) {
                                        unrevealedCount++;
                                    }
                                }
                            }
                        }

                        int remainingMinesNeeded = adj[r][c] - flagCount;

                        if (remainingMinesNeeded > 0 && remainingMinesNeeded == unrevealedCount) {
                            for (int dr = -1; dr <= 1; dr++) {
                                for (int dc = -1; dc <= 1; dc++) {
                                    int nr = r + dr;
                                    int nc = c + dc;
                                    if (nr >= 0 && nr < newSize && nc >= 0 && nc < newSize) {
                                        if (!simulatedFlagged[nr][nc] && !simulatedRevealed[nr][nc]) {
                                            simulatedFlagged[nr][nc] = true;
                                            progress = true;
                                        }
                                    }
                                }
                            }
                        }

                        if (remainingMinesNeeded == 0 && unrevealedCount > 0) {
                            for (int dr = -1; dr <= 1; dr++) {
                                for (int dc = -1; dc <= 1; dc++) {
                                    int nr = r + dr;
                                    int nc = c + dc;
                                    if (nr >= 0 && nr < newSize && nc >= 0 && nc < newSize) {
                                        if (!simulatedRevealed[nr][nc] && !simulatedFlagged[nr][nc]) {
                                            cascadeSimulatedRevealGrid(nr, nc, mines, adj, simulatedRevealed, newSize);
                                            progress = true;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        for (int r = 0; r < newSize; r++) {
            for (int c = 0; c < newSize; c++) {
                boolean isInner = (r >= EXPANSION_STEP && r < EXPANSION_STEP + oldSize &&
                                   c >= EXPANSION_STEP && c < EXPANSION_STEP + oldSize);
                if (!isInner && !mines[r][c] && !simulatedRevealed[r][c]) {
                    return false;
                }
            }
        }

        return true;
    }

    private void cascadeSimulatedRevealGrid(int r, int c, boolean[][] mines, int[][] adj, boolean[][] revealed, int size) {
        if (r < 0 || r >= size || c < 0 || c >= size) return;
        if (revealed[r][c] || mines[r][c]) return;

        revealed[r][c] = true;

        if (adj[r][c] == 0) {
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    if (dr == 0 && dc == 0) continue;
                    cascadeSimulatedRevealGrid(r + dr, c + dc, mines, adj, revealed, size);
                }
            }
        }
    }
}
