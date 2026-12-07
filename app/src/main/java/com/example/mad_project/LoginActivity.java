package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * LoginActivity — username + password login via Cognito.
 *
 * Guests can still tap "Continue as Guest" which bypasses Cognito entirely
 * and marks the session as guest. The SyncManager checks isGuest() before
 * every upload and skips it for guests.
 */
public class LoginActivity extends AppCompatActivity {

    private EditText etUsername;
    private EditText etPassword;
    private TextView tvError;
    private Button btnLogin;
    private TextView tvGoToSignUp;
    private Button btnContinueAsGuest;

    private AuthManager authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authManager = new AuthManager(this);

        // If the user is already logged in (Cognito token still valid),
        // skip this screen entirely.
        if (authManager.isLoggedIn()) {
            goToMain();
            return;
        }

        setContentView(R.layout.activity_login);

        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        tvError = findViewById(R.id.tvError);
        btnLogin = findViewById(R.id.btnLogin);
        tvGoToSignUp = findViewById(R.id.tvGoToSignUp);
        btnContinueAsGuest = findViewById(R.id.btnContinueAsGuest);

        btnLogin.setOnClickListener(v -> attemptLogin());

        tvGoToSignUp.setOnClickListener(v ->
                startActivity(new Intent(this, SignUpActivity.class))
        );

        btnContinueAsGuest.setOnClickListener(v -> {
            authManager.continueAsGuest();
            goToMain();
        });
    }

    private void attemptLogin() {
        String username = etUsername.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (username.isEmpty() || password.isEmpty()) {
            showError("Please enter your username and password");
            return;
        }

        setLoading(true);

        authManager.signIn(username, password,
                () -> runOnUiThread(this::goToMain),
                message -> runOnUiThread(() -> {
                    setLoading(false);
                    showError(message);
                })
        );
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showError(String message) {
        tvError.setText(message);
        tvError.setVisibility(View.VISIBLE);
    }

    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? "Signing in..." : "Login");
        tvError.setVisibility(View.GONE);
    }
}