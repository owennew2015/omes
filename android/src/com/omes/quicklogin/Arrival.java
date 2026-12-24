package com.omes.quicklogin;

/**
 * Tells when acad is really open and signed in. On a phone, acad shows its own page for a moment before
 * sending people to the login page, so being on acad only counts after a detour, and only if it lasts.
 */
final class Arrival {
    private static final int LOOKS = 6; // a second and a half
    private final String home;
    private boolean detoured;
    private int looks;

    /** @param home acad's address, without a path */
    Arrival(String home) {
        this.home = home;
    }

    /** Call with every address the web page goes to. */
    void visited(String url) {
        if (url != null && url.startsWith("http") && !url.equals(home) && !url.startsWith(home + "/")) detoured = true;
    }

    boolean look(Page page, boolean loading) {
        boolean there = detoured && !loading && page != null && !page.login && home.equals(page.origin);
        looks = there ? looks + 1 : 0;
        return looks >= LOOKS;
    }
}
