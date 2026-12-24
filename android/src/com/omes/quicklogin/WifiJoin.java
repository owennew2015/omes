package com.omes.quicklogin;

import java.util.HashSet;

/**
 * Forgets one Wi-Fi network, adds it again and joins it. Call next() a few times a second.
 * When the phone won't let the app do that, next() says SAVE once: show the phone's own "Save this network?"
 * question, then pass the answer to answered().
 */
final class WifiJoin {
    enum State {
        WORKING, JOINED, TURN_ON_WIFI, TURN_ON_LOCATION, NOT_FOUND, UNSUPPORTED, BLOCKED, FORGET_BY_HAND, SAVE, NOT_SAVED, CHECK_LOGIN, FAILED
    }
    private enum Step { TURN_ON, LOOK, FORGET, LEAVE, ASK, JOIN }

    private final Wifi wifi;
    private final String ssid, user, password;
    private Step step = Step.TURN_ON;
    private long since;
    private boolean askedOn, retried, login, asked, declined;
    private int id, connectionsBefore;

    WifiJoin(Wifi wifi, String ssid, String user, String password, long now) {
        this.wifi = wifi;
        this.ssid = ssid;
        this.user = user;
        this.password = password;
        this.since = now;
    }

    State next(long now) {
        switch (step) {
            case TURN_ON:
                if (!wifi.locationOn()) return State.TURN_ON_LOCATION;
                if (!wifi.isOn()) {
                    if (!askedOn) wifi.turnOn();
                    askedOn = true;
                    return now - since > 10000 ? State.TURN_ON_WIFI : State.WORKING;
                }
                return go(Step.LOOK, now);
            case LOOK:
                // Settle everything that could stop us before forgetting a network that works.
                String security = wifi.security(ssid);
                if (security == null) return now - since > 15000 ? State.NOT_FOUND : State.WORKING;
                login = security.equals(Wifi.LOGIN);
                if (!login && !security.equals(Wifi.OPEN)) return State.UNSUPPORTED;
                return go(Step.FORGET, now);
            case FORGET:
                // Android 12 and newer list one saved network twice, under the same id.
                for (int saved : new HashSet<Integer>(wifi.saved(ssid))) {
                    if (!wifi.forget(saved)) return refused(wifi.allowed() ? State.FORGET_BY_HAND : State.BLOCKED, now);
                }
                return go(Step.LEAVE, now);
            case LEAVE:
                if (ssid.equals(wifi.connectedTo()) && now - since < 6000) return State.WORKING;
                id = wifi.add(ssid, login ? user : null, login ? password : null);
                if (id < 0) return refused(State.BLOCKED, now); // nothing is saved any more, so forgetting by hand can't help
                wifi.connect(id);
                return go(Step.JOIN, now);
            case ASK:
                return State.WORKING;
            default:
                if (declined) return State.NOT_SAVED;
                boolean on = ssid.equals(wifi.connectedTo());
                // Right after saving, the phone can still be connected with the account before this one. If that
                // connection lasts, the login didn't change and there is nothing to wait for.
                boolean settled = !asked || wifi.connections() != connectionsBefore || now - since > 10000;
                if (on && wifi.hasNetwork() && settled) return State.JOINED;
                // Android reports "wrong password" even for joins that then succeed, so only the clock decides.
                if (now - since > 40000) {
                    if (!login) return State.FAILED;
                    if (!asked) wifi.forget(id); // or the phone would keep trying, and could get the account locked
                    return State.CHECK_LOGIN;
                }
                if (now - since > 15000 && !retried && !on && !asked) {
                    retried = true;
                    wifi.connect(id);
                }
                return State.WORKING;
        }
    }

    private State refused(State otherwise, long now) {
        if (!wifi.canSave()) return otherwise;
        asked = true;
        connectionsBefore = wifi.connections();
        go(Step.ASK, now);
        return State.SAVE;
    }

    /** Whether the network wants each person's own ID and password. Known once next() has seen the network. */
    boolean needsLogin() { return login; }

    void answered(boolean saved, long now) {
        if (step != Step.ASK) return;
        declined = !saved;
        go(Step.JOIN, now);
    }

    private State go(Step next, long now) {
        step = next;
        since = now;
        return State.WORKING;
    }
}
