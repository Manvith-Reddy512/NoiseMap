package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Context;
import android.content.SharedPreferences;

import com.amazonaws.mobileconnectors.cognitoidentityprovider.CognitoDevice;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.CognitoUser;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.CognitoUserAttributes;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.CognitoUserPool;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.CognitoUserSession;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.continuations.AuthenticationContinuation;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.continuations.AuthenticationDetails;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.continuations.ChallengeContinuation;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.continuations.MultiFactorAuthenticationContinuation;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.handlers.AuthenticationHandler;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.handlers.GenericHandler;
import com.amazonaws.mobileconnectors.cognitoidentityprovider.handlers.SignUpHandler;
import com.amazonaws.regions.Regions;
import com.amazonaws.services.cognitoidentityprovider.model.SignUpResult;

/**
 * AuthManager is the single place that talks to AWS Cognito.
 *
 * It handles:
 *   - signUp()        — creates a new account (username, email, password)
 *   - confirmSignUp() — submits the verification code Cognito emails after signUp
 *   - signIn()        — authenticates and gets tokens
 *   - signOut()       — clears the session
 *   - isLoggedIn()    — quick check: do we have a logged-in user right now?
 *   - getCurrentUsername() — who is currently logged in
 *
 * We also persist a lightweight session in SharedPreferences so the app
 * doesn't ask you to log in every time you open it.  Cognito's own token
 * refresh handles expiry automatically when the user is properly signed in.
 */
public class AuthManager {

    private static final String PREFS_NAME = "noisemap_auth";
    private static final String KEY_USERNAME = "current_username";
    private static final String KEY_IS_GUEST = "is_guest";

    private final Context context;
    private final CognitoUserPool userPool;
    private final SharedPreferences prefs;

    // Simple result callbacks — lambdas in the Activities use these.
    public interface OnSuccess { void run(); }
    public interface OnFailure { void run(String message); }

    public AuthManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        userPool = new CognitoUserPool(
                this.context,
                CognitoConfig.USER_POOL_ID,
                CognitoConfig.APP_CLIENT_ID,
                null, // no client secret for a mobile app
                Regions.fromName(CognitoConfig.REGION)
        );
    }

    // =====================================================================
    //  GUEST
    // =====================================================================

    /** Marks the session as a guest and persists it. */
    public void continueAsGuest() {
        prefs.edit()
                .putBoolean(KEY_IS_GUEST, true)
                .remove(KEY_USERNAME)
                .apply();
    }

    public boolean isGuest() {
        return prefs.getBoolean(KEY_IS_GUEST, false);
    }

    // =====================================================================
    //  SIGN UP
    // =====================================================================

    /**
     * Creates a new Cognito account. Cognito will email a verification code
     * to the address provided. The user must call confirmSignUp() next.
     */
    public void signUp(String username, String email, String password,
                       OnSuccess onSuccess, OnFailure onFailure) {
        CognitoUserAttributes attributes = new CognitoUserAttributes();
        attributes.addAttribute("email", email);

        userPool.signUpInBackground(username, password, attributes, null,
                new SignUpHandler() {
                    @Override
                    public void onSuccess(CognitoUser user, SignUpResult signUpResult) {
                        // signUpResult.getUserConfirmed() indicates if user is confirmed
                        onSuccess.run();
                    }

                    @Override
                    public void onFailure(Exception e) {
                        onFailure.run(friendlyError(e));
                    }
                });
    }

    // =====================================================================
    //  CONFIRM SIGN UP (verification code from email)
    // =====================================================================

    public void confirmSignUp(String username, String code,
                              OnSuccess onSuccess, OnFailure onFailure) {
        CognitoUser user = userPool.getUser(username);
        user.confirmSignUpInBackground(code, true, new GenericHandler() {
            @Override
            public void onSuccess() {
                onSuccess.run();
            }

            @Override
            public void onFailure(Exception e) {
                onFailure.run(friendlyError(e));
            }
        });
    }

    // =====================================================================
    //  SIGN IN
    // =====================================================================

    public void signIn(String username, String password,
                       OnSuccess onSuccess, OnFailure onFailure) {
        CognitoUser user = userPool.getUser(username);

        user.getSessionInBackground(new AuthenticationHandler() {

            @Override
            public void onSuccess(CognitoUserSession session, CognitoDevice device) {
                // Session is valid — persist the username locally.
                prefs.edit()
                        .putString(KEY_USERNAME, username)
                        .putBoolean(KEY_IS_GUEST, false)
                        .apply();
                onSuccess.run();
            }

            @Override
            public void getAuthenticationDetails(
                    AuthenticationContinuation continuation, String userId) {
                // Cognito is asking for credentials — provide them.
                AuthenticationDetails details = new AuthenticationDetails(
                        username, password, null);
                continuation.setAuthenticationDetails(details);
                continuation.continueTask();
            }

            @Override
            public void getMFACode(MultiFactorAuthenticationContinuation continuation) {
                // MFA not enabled — nothing to do.
            }

            @Override
            public void authenticationChallenge(ChallengeContinuation continuation) {
                // No custom challenges set up.
            }

            @Override
            public void onFailure(Exception e) {
                onFailure.run(friendlyError(e));
            }
        });
    }

    // =====================================================================
    //  SIGN OUT
    // =====================================================================

    public void signOut() {
        CognitoUser user = userPool.getCurrentUser();
        if (user != null) {
            user.signOut();
        }
        prefs.edit()
                .remove(KEY_USERNAME)
                .putBoolean(KEY_IS_GUEST, false)
                .apply();
    }

    // =====================================================================
    //  STATE CHECKS
    // =====================================================================

    public boolean isLoggedIn() {
        return !isGuest() && prefs.contains(KEY_USERNAME);
    }

    public String getCurrentUsername() {
        return prefs.getString(KEY_USERNAME, null);
    }

    public String getActiveUsername() {
        if (isLoggedIn()) {
            return getCurrentUsername();
        }
        return "guest";
    }

    // =====================================================================
    //  HELPERS
    // =====================================================================

    /**
     * Cognito throws Java exceptions with long class names. This pulls out
     * just the useful message.
     */
    private String friendlyError(Exception e) {
        if (e == null) return "Unknown error";
        String msg = e.getMessage();
        if (msg == null) return e.getClass().getSimpleName();
        // Strip the AWS exception class prefix if present.
        if (msg.contains("(")) {
            return msg.substring(0, msg.indexOf("(")).trim();
        }
        return msg;
    }
}