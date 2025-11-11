package com.example.minesweeper;
import androidx.appcompat.app.AppCompatActivity;
import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private static final int BOARD_SIZE = 3;
    private static final int TOTAL_CELLS = BOARD_SIZE * BOARD_SIZE;

    private Button[][] buttons = new Button[BOARD_SIZE][BOARD_SIZE];
    private int[][] board = new int[BOARD_SIZE][BOARD_SIZE];
    private TextView statusTextView, currentScoreTextView, highScoreTextView;
    private Button resetButton;
    private Spinner mineCountSpinner;
    private GridLayout gridLayout;

    private HighScoresDbHelper dbHelper; // SQLite Database Helper instance

    private boolean gameOver = false;
    private int currentScore = 0;
    private int highScore = 0;
    private int numMines = 2;

    // Board key:
    // 1 = Mine (unrevealed)
    // 2 = Empty cell with 0 adjacent mines (unrevealed)
    // 3+ = Adjacent Mine Count (e.g., 3 means 1 adjacent mine)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize SQLite Database Helper
        dbHelper = new HighScoresDbHelper(this);

        // UI Initialization
        statusTextView = findViewById(R.id.statusTextView);
        currentScoreTextView = findViewById(R.id.currentScoreTextView);
        highScoreTextView = findViewById(R.id.highScoreTextView);
        resetButton = findViewById(R.id.resetButton);
        mineCountSpinner = findViewById(R.id.mineCountSpinner);
        gridLayout = findViewById(R.id.mineGrid);

        // Load High Score from SQLite
        loadHighScore();

        // Initialize Buttons (create the UI grid)
        initializeButtons();

        // Mine Count Selection Listener
        mineCountSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                try {
                    String selectedMineCount = parent.getItemAtPosition(position).toString();
                    int newMines = Integer.parseInt(selectedMineCount);

                    if (newMines >= TOTAL_CELLS) {
                        Toast.makeText(MainActivity.this, "Too many mines! Max is " + (TOTAL_CELLS - 1), Toast.LENGTH_LONG).show();
                        mineCountSpinner.setSelection(0);
                        numMines = 2;
                    } else {
                        numMines = newMines;
                    }
                    resetGame();
                } catch (NumberFormatException e) {
                    numMines = 2;
                    resetGame();
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) { /* Do nothing */ }
        });

        // Reset Button Setup
        resetButton.setOnClickListener(v -> resetGame());

        // Initial Game Start
        resetGame();
    }

    // ---------------------------------------------------------------------------------------------
    // --- UI Setup ---
    // ---------------------------------------------------------------------------------------------

    private void initializeButtons() {
        gridLayout.removeAllViews();
        for (int i = 0; i < BOARD_SIZE; i++) {
            for (int j = 0; j < BOARD_SIZE; j++) {
                Button button = new Button(this);
                buttons[i][j] = button;

                GridLayout.LayoutParams params = new GridLayout.LayoutParams();
                int sizeDp = (int) getResources().getDisplayMetrics().density * 80;
                params.width = sizeDp;
                params.height = sizeDp;
                params.rowSpec = GridLayout.spec(i);
                params.columnSpec = GridLayout.spec(j);
                button.setLayoutParams(params);

                button.setText("");
                button.setTextSize(18);
                button.setOnClickListener(new CellClickListener(i, j));
                gridLayout.addView(button);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // --- Score Management (SQLite Implementation) ---
    // ---------------------------------------------------------------------------------------------

    private void loadHighScore() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        String[] projection = { HighScoresDbHelper.COLUMN_SCORE };

        // Query the database to find the highest score
        Cursor cursor = db.query(
                HighScoresDbHelper.TABLE_NAME,
                projection,
                null,
                null,
                null,
                null,
                HighScoresDbHelper.COLUMN_SCORE + " DESC", // Order by score descending
                "1" // Limit to one result
        );

        highScore = 0;
        if (cursor.moveToFirst()) {
            highScore = cursor.getInt(cursor.getColumnIndexOrThrow(HighScoresDbHelper.COLUMN_SCORE));
        }
        cursor.close();

        updateScoreDisplays();
    }

    private void saveHighScore() {
        // Only save if the current score beats the high score
        if (currentScore > highScore) {
            highScore = currentScore;

            SQLiteDatabase db = dbHelper.getWritableDatabase();

            ContentValues values = new ContentValues();
            values.put(HighScoresDbHelper.COLUMN_SCORE, currentScore);

            long newRowId = db.insert(HighScoresDbHelper.TABLE_NAME, null, values);

            if (newRowId != -1) {
                Toast.makeText(this, "New High Score Saved!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Failed to save high score.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void updateScore(int points) {
        currentScore += points;
        updateScoreDisplays();
    }

    private void updateScoreDisplays() {
        currentScoreTextView.setText("Score: " + currentScore);
        highScoreTextView.setText("High Score: " + highScore);
    }

    // ---------------------------------------------------------------------------------------------
    // --- Game Logic ---
    // ---------------------------------------------------------------------------------------------

    private void resetGame() {
        gameOver = false;
        currentScore = 0;
        updateScoreDisplays();
        statusTextView.setText("Game in progress (" + numMines + " mines)");

        for (int i = 0; i < BOARD_SIZE; i++) {
            for (int j = 0; j < BOARD_SIZE; j++) {
                board[i][j] = 2; // Default to '2' (Empty/0 adjacent mines)
                buttons[i][j].setText("");
                buttons[i][j].setEnabled(true);
                // SETTING THE DARK GRAY GRID COLOR
                buttons[i][j].setBackgroundColor(Color.DKGRAY);
            }
        }

        placeMines();
        calculateAdjacentCounts();
    }

    private void placeMines() {
        Random random = new Random();
        int minesPlaced = 0;
        while (minesPlaced < numMines) {
            int r = random.nextInt(BOARD_SIZE);
            int c = random.nextInt(BOARD_SIZE);

            if (board[r][c] != 1) {
                board[r][c] = 1; // 1 = Mine
                minesPlaced++;
            }
        }
    }

    private void calculateAdjacentCounts() {
        for (int i = 0; i < BOARD_SIZE; i++) {
            for (int j = 0; j < BOARD_SIZE; j++) {
                if (board[i][j] == 1) continue; // Skip if it's a mine

                int count = 0;
                for (int dr = -1; dr <= 1; dr++) {
                    for (int dc = -1; dc <= 1; dc++) {
                        if (dr == 0 && dc == 0) continue;

                        int nr = i + dr;
                        int nc = j + dc;

                        if (nr >= 0 && nr < BOARD_SIZE && nc >= 0 && nc < BOARD_SIZE && board[nr][nc] == 1) {
                            count++;
                        }
                    }
                }
                // Store count + 2 (3 means 1 adjacent mine, 2 means 0 adjacent mines)
                board[i][j] = count + 2;
            }
        }
    }

    // Inner class for handling button clicks
    private class CellClickListener implements View.OnClickListener {
        private int row;
        private int col;

        public CellClickListener(int row, int col) {
            this.row = row;
            this.col = col;
        }

        @Override
        public void onClick(View v) {
            if (gameOver || !buttons[row][col].isEnabled()) {
                return;
            }

            Button clickedButton = (Button) v;
            int cellValue = board[row][col];

            // Check if the cell is a mine (board value == 1)
            if (cellValue == 1) {
                // Game Over logic
                saveHighScore();
                clickedButton.setText("💣");
                clickedButton.setBackgroundColor(Color.RED);
                statusTextView.setText("BOOM! Game Over!");
                revealAllMines();
                gameOver = true;
            } else {
                // Successful click (cellValue >= 2)
                updateScore(10);

                int adjacentMines = cellValue - 2; // Actual count is stored value - 2

                if (adjacentMines > 0) {
                    // Show adjacent mine count
                    clickedButton.setText(String.valueOf(adjacentMines));
                    clickedButton.setBackgroundColor(Color.WHITE); // Revealed color
                } else {
                    // Empty cell (0 adjacent mines)
                    clickedButton.setText("");
                    clickedButton.setBackgroundColor(Color.LTGRAY); // Revealed empty cell color
                }
                clickedButton.setEnabled(false);
                checkWinCondition();
            }
        }
    }

    private void checkWinCondition() {
        int nonMineCells = 0;
        int revealedCells = 0;

        for (int i = 0; i < BOARD_SIZE; i++) {
            for (int j = 0; j < BOARD_SIZE; j++) {
                if (board[i][j] != 1) {
                    nonMineCells++;
                    if (!buttons[i][j].isEnabled()) {
                        revealedCells++;
                    }
                }
            }
        }

        if (nonMineCells == revealedCells) {
            saveHighScore();
            statusTextView.setText("You Win! 🎉 Final Score: " + currentScore);
            gameOver = true;
            revealAllMines();
        }
    }

    private void revealAllMines() {
        for (int i = 0; i < BOARD_SIZE; i++) {
            for (int j = 0; j < BOARD_SIZE; j++) {
                if (board[i][j] == 1) {
                    buttons[i][j].setText("💣");
                    buttons[i][j].setBackgroundColor(Color.RED);
                } else if (buttons[i][j].isEnabled()) {
                    int count = board[i][j] - 2;
                    if (count > 0) {
                        buttons[i][j].setText(String.valueOf(count));
                        buttons[i][j].setBackgroundColor(Color.WHITE);
                    } else {
                        buttons[i][j].setBackgroundColor(Color.LTGRAY);
                    }
                }
                buttons[i][j].setEnabled(false);
            }
        }
    }
}