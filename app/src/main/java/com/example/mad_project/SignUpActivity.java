package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * SignUpActivity — username, email, password, confirm password.
 *
 * After a successful signUp(), Cognito emails a verification code. We swap
 * the sign-up form for a verification form in the SAME Activity instead of
 * navigating to a new one — keeps it simple.
 *
 * Once verified, we send the user back to LoginActivity (not straight in,
 * because the sign-in call is a separate Cognito step).
 */
public class SignUpActivity extends AppCompatActivity {

    private LinearLayout layoutSignUpForm;
    private LinearLayout layoutVerification;

    private EditText etUsername;
    private EditText etEmail;
    private EditText etPassword;
    private EditText etConfirmPassword;
    private TextView tvError;
    private Button btnSignUp;
    private TextView tvGoToLogin;

    private EditText etVerificationCode;
    private TextView tvVerificationHint;
    private TextView tvVerificationError;
    private Button btnConfirm;

    private AuthManager authManager;
    private String pendingUsername; // kept so we can call confirmSignUp later

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);

        authManager = new AuthManager(this);

        layoutSignUpForm = findViewById(R.id.layoutSignUpForm);
        layoutVerification = findViewById(R.id.layoutVerification);

        etUsername = findViewById(R.id.etUsername);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        tvError = findViewById(R.id.tvError);
        btnSignUp = findViewById(R.id.btnSignUp);
        tvGoToLogin = findViewById(R.id.tvGoToLogin);

        etVerificationCode = findViewById(R.id.etVerificationCode);
        tvVerificationHint = findViewById(R.id.tvVerificationHint);
        tvVerificationError = findViewById(R.id.tvVerificationError);
        btnConfirm = findViewById(R.id.btnConfirm);

        btnSignUp.setOnClickListener(v -> attemptSignUp());
        btnConfirm.setOnClickListener(v -> attemptConfirm());
        tvGoToLogin.setOnClickListener(v -> finish());
    }

    private void attemptSignUp() {
        String username = etUsername.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();
        String confirmPassword = etConfirmPassword.getText().toString();

        if (username.isEmpty() || email.isEmpty()
                || password.isEmpty() || confirmPassword.isEmpty()) {
            showSignUpError("Please fill in all fields");
            return;
        }
        if (!password.equals(confirmPassword)) {
            showSignUpError("Passwords do not match");
            return;
        }
        // Cognito requires at least 8 characters by default.
        if (password.length() < 8) {
            showSignUpError("Password must be at least 8 characters");
            return;
        }

        setSignUpLoading(true);
        pendingUsername = username;

        authManager.signUp(username, email, password,
                () -> runOnUiThread(this::showVerificationForm),
                message -> runOnUiThread(() -> {
                    setSignUpLoading(false);
                    showSignUpError(message);
                })
        );
    }

    private void attemptConfirm() {
        String code = etVerificationCode.getText().toString().trim();

        if (code.isEmpty()) {
            showVerificationError("Please enter the code from your email");
            return;
        }

        btnConfirm.setEnabled(false);
        btnConfirm.setText("Verifying...");

        authManager.confirmSignUp(pendingUsername, code,
                () -> runOnUiThread(this::goToLogin),
                message -> runOnUiThread(() -> {
                    btnConfirm.setEnabled(true);
                    btnConfirm.setText("Verify & Continue");
                    showVerificationError(message);
                })
        );
    }

    private void showVerificationForm() {
        tvVerificationHint.setText("We sent a verification code to your email. Enter it below.");
        layoutSignUpForm.setVisibility(View.GONE);
        layoutVerification.setVisibility(View.VISIBLE);
    }

    private void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    private void showSignUpError(String msg) {
        tvError.setText(msg);
        tvError.setVisibility(View.VISIBLE);
    }

    private void showVerificationError(String msg) {
        tvVerificationError.setText(msg);
        tvVerificationError.setVisibility(View.VISIBLE);
    }

    private void setSignUpLoading(boolean loading) {
        btnSignUp.setEnabled(!loading);
        btnSignUp.setText(loading ? "Creating account..." : "Create Account");
        tvError.setVisibility(View.GONE);
    }
}