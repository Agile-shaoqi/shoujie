package com.shoujie.app;

/** GitHub Releases update source. Fill these two names after creating the repository. */
public final class UpdateConfig {
    public static final String GITHUB_OWNER = "Agile-shaoqi";
    public static final String GITHUB_REPO = "shoujie";
    public static final String MANIFEST_URL =
            "https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO
                    + "/releases/latest/download/latest.json";

    public static boolean isConfigured() {
        return GITHUB_OWNER != null && !GITHUB_OWNER.startsWith("YOUR_")
                && GITHUB_REPO != null && !GITHUB_REPO.startsWith("YOUR_");
    }

    private UpdateConfig() {
    }
}
