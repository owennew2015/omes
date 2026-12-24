package com.omes.quicklogin;

/** Works out the next move on one login page. Presses Login at most once. */
final class SignIn {
    enum Act { WAIT, FILL, PRESS, ASK, REJECTED, NEEDS_PERSON, TIMEOUT }

    private static final int MAX_FILLS = 3;
    private final HostPolicy policy;
    private final int patience; // how long to wait for a login form
    private long waitingSince;
    private int fills;
    private long filledAt = -1, pressedAt = -1;
    private Act settled;

    SignIn(HostPolicy policy, long now, int patience) {
        this.policy = policy;
        this.waitingSince = now;
        this.patience = patience;
    }

    void filled(long now) {
        fills++;
        filledAt = now;
    }

    void pressed(long now) {
        pressedAt = now;
    }

    Act next(long now, Page page) {
        if (settled != null) return settled;
        Act act = pressedAt >= 0 ? afterPress(now, page) : filledAt >= 0 ? afterFill(now, page) : beforeFill(now, page);
        if (act == Act.REJECTED || act == Act.NEEDS_PERSON || act == Act.TIMEOUT) settled = act;
        return act;
    }

    private Act beforeFill(long now, Page page) {
        if (page != null && page.login) {
            if (policy.allowed(page.origin)) return Act.FILL;
            waitingSince = now;
            return Act.ASK;
        }
        return now - waitingSince > patience ? Act.TIMEOUT : Act.WAIT;
    }

    private Act afterFill(long now, Page page) {
        if (page != null) {
            if (page.extra) return Act.NEEDS_PERSON;
            if (page.login && !policy.allowed(page.origin)) return Act.ASK;
            if (page.login && page.empty) return fills < MAX_FILLS ? Act.FILL : Act.NEEDS_PERSON;
            if (page.login && page.ready) return Act.PRESS;
        }
        return now - filledAt > 10000 ? Act.NEEDS_PERSON : Act.WAIT;
    }

    private Act afterPress(long now, Page page) {
        if (page != null && !page.error.isEmpty()) return Act.REJECTED;
        boolean stillThere = page != null && page.login;
        return now - pressedAt > (stillThere ? 8000 : 30000) ? Act.NEEDS_PERSON : Act.WAIT;
    }
}
