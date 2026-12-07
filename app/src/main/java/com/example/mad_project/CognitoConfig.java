package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

/**
 * The ONE place all AWS Cognito identifiers live.
 * Fill these in after completing the Cognito setup steps in cognito_setup_steps.txt.
 */
public class CognitoConfig {

    // TODO: paste your values here from the Cognito console.
    // Example: "ap-south-1_AbCdEfGhI"
    public static final String USER_POOL_ID = "eu-north-1_R5jgjeWtx";

    // Example: "3abc4defghij5klmno"
    public static final String APP_CLIENT_ID = "PASTE_YOUR_APP_CLIENT_ID_HERE"; // AWS Console → Cognito → your User Pool → overview page (Pool ID) and App Integration → App clients (Client ID)

    // The AWS region your User Pool lives in, e.g. "ap-south-1" for Mumbai.
    public static final String REGION = "eu-north-1";

    public static boolean isConfigured() {
        return !USER_POOL_ID.startsWith("PASTE_")
                && !APP_CLIENT_ID.startsWith("PASTE_")
                && !REGION.startsWith("PASTE_");
    }
}